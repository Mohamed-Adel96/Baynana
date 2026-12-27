package com.example.core.crypto

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class HybridIdentityPublicKeys(
    val ecdhPublicKeyBase64: String,
    val x25519PublicKeyBase64: String,
    val mlKemPublicKeyBase64: String,
    val ed25519PublicKeyBase64: String
)

data class PartnerHybridPublicKeys(
    val x25519PublicKeyBase64: String,
    val mlKemPublicKeyBase64: String,
    val ed25519PublicKeyBase64: String
)

class CryptoManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()

    @Volatile
    private var inMemoryTestWrapKey: SecretKey? = null

    @Volatile
    var isHardwareKeystoreActive: Boolean = false
        private set

    init {
        isHardwareKeystoreActive = !isRobolectricRuntime() && getOrCreateKeystoreKey() != null
    }

    @Synchronized
    fun getOrCreateIdentityKeyPair(): KeyPair {
        val existingPub = prefs.getString(KEY_PUBLIC, null)
        val existingPriv = prefs.getString(KEY_PRIVATE_WRAPPED, null)
        if (existingPub != null && existingPriv != null) {
            runCatching {
                val pubBytes = Base64.decode(existingPub, Base64.NO_WRAP)
                val privWrapped = Base64.decode(existingPriv, Base64.NO_WRAP)
                val privBytes = unwrapWithKeystore(privWrapped, migrateKey = KEY_PRIVATE_WRAPPED)
                val kf = KeyFactory.getInstance("EC")
                val pubKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))
                val privKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
                ParanoiaC4Cipher.zeroize(privBytes)
                return KeyPair(pubKey, privKey)
            }
        }

        // Generate ECDH P-384 (secp384r1) keypair (falls back to P-256 if device hardware lacks P-384)
        val kp = runCatching {
            KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp384r1"), random)
            }.generateKeyPair()
        }.getOrElse {
            KeyPairGenerator.getInstance("EC").apply {
                initialize(ECGenParameterSpec("secp256r1"), random)
            }.generateKeyPair()
        }
        val privEncoded = kp.private.encoded
        val wrappedPriv = wrapWithKeystore(privEncoded)
        ParanoiaC4Cipher.zeroize(privEncoded)
        prefs.edit {
            putString(KEY_PUBLIC, Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP))
            putString(KEY_PRIVATE_WRAPPED, Base64.encodeToString(wrappedPriv, Base64.NO_WRAP))
        }
        return kp
    }

    fun getPublicKeyBase64(): String {
        val kp = getOrCreateIdentityKeyPair()
        return Base64.encodeToString(kp.public.encoded, Base64.NO_WRAP)
    }

    @Synchronized
    fun getOrCreateX25519KeyPair(): HybridPostQuantumCrypto.RawKeyPair =
        getOrCreateWrappedRawKeyPair(KEY_X25519_PUB, KEY_X25519_PRIV_WRAPPED, 32, 32) {
            HybridPostQuantumCrypto.generateX25519KeyPair(random)
        }

    @Synchronized
    fun getOrCreateMlKem768KeyPair(): HybridPostQuantumCrypto.RawKeyPair =
        getOrCreateWrappedRawKeyPair(KEY_MLKEM_PUB, KEY_MLKEM_PRIV_WRAPPED, 1184, 2400) {
            HybridPostQuantumCrypto.generateMlKem768KeyPair(random)
        }

    @Synchronized
    fun getOrCreateEd25519KeyPair(): HybridPostQuantumCrypto.RawKeyPair =
        getOrCreateWrappedRawKeyPair(KEY_ED25519_PUB, KEY_ED25519_PRIV_WRAPPED, 32, 32) {
            HybridPostQuantumCrypto.generateEd25519KeyPair(random)
        }

    fun getMyHybridPublicKeys(): HybridIdentityPublicKeys {
        val ecdhPub = getPublicKeyBase64()
        val x25519 = getOrCreateX25519KeyPair()
        val mlKem = getOrCreateMlKem768KeyPair()
        val ed25519 = getOrCreateEd25519KeyPair()
        return HybridIdentityPublicKeys(
            ecdhPublicKeyBase64 = ecdhPub,
            x25519PublicKeyBase64 = Base64.encodeToString(x25519.publicKey, Base64.NO_WRAP),
            mlKemPublicKeyBase64 = Base64.encodeToString(mlKem.publicKey, Base64.NO_WRAP),
            ed25519PublicKeyBase64 = Base64.encodeToString(ed25519.publicKey, Base64.NO_WRAP)
        )
    }

    fun signHandshakeBundle(
        deviceId: String,
        ecdhPubBase64: String,
        x25519PubBase64: String,
        mlKemPubBase64: String,
        ephemeralX25519PubBase64: String,
        kemCiphertextBase64: String? = null
    ): String {
        val edKp = getOrCreateEd25519KeyPair()
        val transcript = buildHandshakeTranscript(
            deviceId = deviceId,
            ecdhPubBase64 = ecdhPubBase64,
            x25519PubBase64 = x25519PubBase64,
            mlKemPubBase64 = mlKemPubBase64,
            ephemeralX25519PubBase64 = ephemeralX25519PubBase64,
            kemCiphertextBase64 = kemCiphertextBase64
        )
        val sig = HybridPostQuantumCrypto.ed25519Sign(edKp.privateKey, transcript)
        ParanoiaC4Cipher.zeroize(edKp.privateKey)
        return Base64.encodeToString(sig, Base64.NO_WRAP)
    }

    fun verifyHandshakeBundle(
        ed25519PubBase64: String?,
        signatureBase64: String?,
        deviceId: String,
        ecdhPubBase64: String,
        x25519PubBase64: String?,
        mlKemPubBase64: String?,
        ephemeralX25519PubBase64: String?,
        kemCiphertextBase64: String? = null
    ): Boolean {
        if (ed25519PubBase64.isNullOrBlank() || signatureBase64.isNullOrBlank() ||
            x25519PubBase64.isNullOrBlank() || mlKemPubBase64.isNullOrBlank() ||
            ephemeralX25519PubBase64.isNullOrBlank()
        ) return false
        return runCatching {
            val edPub = Base64.decode(ed25519PubBase64, Base64.NO_WRAP)
            val sig = Base64.decode(signatureBase64, Base64.NO_WRAP)
            val transcript = buildHandshakeTranscript(
                deviceId = deviceId,
                ecdhPubBase64 = ecdhPubBase64,
                x25519PubBase64 = x25519PubBase64,
                mlKemPubBase64 = mlKemPubBase64,
                ephemeralX25519PubBase64 = ephemeralX25519PubBase64,
                kemCiphertextBase64 = kemCiphertextBase64
            )
            HybridPostQuantumCrypto.ed25519Verify(edPub, transcript, sig)
        }.getOrDefault(false)
    }

    private fun buildHandshakeTranscript(
        deviceId: String,
        ecdhPubBase64: String,
        x25519PubBase64: String,
        mlKemPubBase64: String,
        ephemeralX25519PubBase64: String,
        kemCiphertextBase64: String?
    ): ByteArray {
        val ctPart = kemCiphertextBase64.orEmpty()
        return "BAYNANA-HS-V3|$deviceId|$ecdhPubBase64|$x25519PubBase64|$mlKemPubBase64|$ephemeralX25519PubBase64|$ctPart"
            .toByteArray(Charsets.UTF_8)
    }

    @Synchronized
    fun getOrCreateDatabaseKey(): ByteArray {
        val wrappedStr = prefs.getString(KEY_DB_KEY_WRAPPED, null)
        if (!wrappedStr.isNullOrBlank()) {
            val restored = runCatching {
                unwrapWithKeystore(Base64.decode(wrappedStr, Base64.NO_WRAP), migrateKey = KEY_DB_KEY_WRAPPED)
            }.getOrNull()
            if (restored != null && restored.size == 32) {
                return restored
            }
        }
        val newKey = ByteArray(32).also { random.nextBytes(it) }
        val wrapped = wrapWithKeystore(newKey)
        prefs.edit {
            putString(KEY_DB_KEY_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
        }
        return newKey
    }

    private fun getOrCreateWrappedRawKeyPair(
        pubPrefKey: String,
        privPrefKey: String,
        expectedPubLen: Int,
        expectedPrivLen: Int,
        generator: () -> HybridPostQuantumCrypto.RawKeyPair
    ): HybridPostQuantumCrypto.RawKeyPair {
        val existingPub = prefs.getString(pubPrefKey, null)
        val existingPriv = prefs.getString(privPrefKey, null)
        if (!existingPub.isNullOrBlank() && !existingPriv.isNullOrBlank()) {
            val restored = runCatching {
                val pub = Base64.decode(existingPub, Base64.NO_WRAP)
                val priv = unwrapWithKeystore(Base64.decode(existingPriv, Base64.NO_WRAP), migrateKey = privPrefKey)
                if (pub.size == expectedPubLen && priv.size == expectedPrivLen) {
                    HybridPostQuantumCrypto.RawKeyPair(pub, priv)
                } else {
                    ParanoiaC4Cipher.zeroize(priv)
                    null
                }
            }.getOrNull()
            if (restored != null) return restored
        }
        val kp = generator()
        val wrappedPriv = wrapWithKeystore(kp.privateKey)
        prefs.edit {
            putString(pubPrefKey, Base64.encodeToString(kp.publicKey, Base64.NO_WRAP))
            putString(privPrefKey, Base64.encodeToString(wrappedPriv, Base64.NO_WRAP))
        }
        return kp
    }

    private fun rawEcdhSecret(partnerPublicKeyBase64: String): ByteArray {
        val kp = getOrCreateIdentityKeyPair()
        val partnerPubBytes = Base64.decode(partnerPublicKeyBase64, Base64.NO_WRAP)
        val partnerPub = KeyFactory.getInstance("EC")
            .generatePublic(X509EncodedKeySpec(partnerPubBytes))

        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(kp.private)
        ka.doPhase(partnerPub, true)
        return ka.generateSecret()
    }

    fun deriveSharedSessionKey(partnerPublicKeyBase64: String): ByteArray {
        val kp = getOrCreateIdentityKeyPair()
        val partnerPubBytes = Base64.decode(partnerPublicKeyBase64, Base64.NO_WRAP)
        val rawSecret = rawEcdhSecret(partnerPublicKeyBase64)
        val orderedInfo = sortPairBytes(kp.public.encoded, partnerPubBytes)
        return try {
            ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = rawSecret,
                salt = "Baynana-C4-2048-E2EE-v2".toByteArray(Charsets.UTF_8),
                info = orderedInfo,
                length = ParanoiaC4Cipher.MASTER_KEY_BYTES
            )
        } finally {
            ParanoiaC4Cipher.zeroize(rawSecret)
        }
    }

    fun deriveHybridSessionRootKey2048(
        partnerEcdhPublicKeyBase64: String,
        partnerX25519PublicKeyBase64: String,
        myEphemeralX25519PrivateKey: ByteArray,
        partnerEphemeralX25519PublicKeyBase64: String,
        mlKemSharedSecret: ByteArray
    ): ByteArray {
        val ecdhSecret = rawEcdhSecret(partnerEcdhPublicKeyBase64)
        val myX25519 = getOrCreateX25519KeyPair()
        val partnerXPub = Base64.decode(partnerX25519PublicKeyBase64, Base64.NO_WRAP)
        val partnerEphemPub = Base64.decode(partnerEphemeralX25519PublicKeyBase64, Base64.NO_WRAP)
        val xIdSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(myX25519.privateKey, partnerXPub)
        val xEpSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(myEphemeralX25519PrivateKey, partnerEphemPub)

        val myEcdhPubBytes = getOrCreateIdentityKeyPair().public.encoded
        val partnerEcdhPubBytes = Base64.decode(partnerEcdhPublicKeyBase64, Base64.NO_WRAP)
        val transcript = sortPairBytes(myEcdhPubBytes, partnerEcdhPubBytes) +
            sortPairBytes(myX25519.publicKey, partnerXPub)

        return try {
            HybridPostQuantumCrypto.deriveHybridRootKey2048(
                ecdhP384Secret = ecdhSecret,
                x25519IdentitySecret = xIdSecret,
                x25519EphemeralSecret = xEpSecret,
                mlKem768Secret = mlKemSharedSecret,
                transcriptInfo = transcript
            )
        } finally {
            ParanoiaC4Cipher.zeroize(ecdhSecret, myX25519.privateKey, xIdSecret, xEpSecret)
        }
    }

    /**
     * Seals a Private Relay envelope with per-message Forward Secrecy using a fresh ephemeral
     * X25519 key + post-quantum ML-KEM-768 encapsulation + C4V3 with bound metadata AAD.
     * Falls back to legacy C4V2 only if partner PQ keys have not been exchanged yet.
     */
    fun sealPrivateRelayEnvelope(
        plaintext: String,
        partnerEcdhPubBase64: String,
        envelopeId: String,
        mailboxId: String,
        senderTag: String,
        recipientTag: String,
        createdAt: Long,
        fallbackSessionKey: ByteArray
    ): String {
        val partnerPq = getSavedPartnerHybridKeys()
        if (partnerPq == null) {
            return encryptString(plaintext, fallbackSessionKey)
        }
        val ephem = HybridPostQuantumCrypto.generateX25519KeyPair(random)
        val partnerXPub = Base64.decode(partnerPq.x25519PublicKeyBase64, Base64.NO_WRAP)
        val partnerKemPub = Base64.decode(partnerPq.mlKemPublicKeyBase64, Base64.NO_WRAP)
        val ecdhSecret = rawEcdhSecret(partnerEcdhPubBase64)
        val myX = getOrCreateX25519KeyPair()
        val xIdSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(myX.privateKey, partnerXPub)
        val xEpSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(ephem.privateKey, partnerXPub)
        val kem = HybridPostQuantumCrypto.mlKem768Encapsulate(partnerKemPub, random)

        val ephemB64 = Base64.encodeToString(ephem.publicKey, Base64.NO_WRAP)
        val kemCtB64 = Base64.encodeToString(kem.ciphertext, Base64.NO_WRAP)
        val aad = "PQENV1|$envelopeId|$mailboxId|$senderTag|$recipientTag|$createdAt|$ephemB64"
            .toByteArray(Charsets.UTF_8)

        val envKey = HybridPostQuantumCrypto.deriveHybridRootKey2048(
            ecdhP384Secret = ecdhSecret,
            x25519IdentitySecret = xIdSecret,
            x25519EphemeralSecret = xEpSecret,
            mlKem768Secret = kem.sharedSecret,
            transcriptInfo = aad
        )
        return try {
            val ct = ParanoiaC4Cipher.encryptC42048V3(plaintext.toByteArray(Charsets.UTF_8), envKey, aad, random)
            val ctB64 = Base64.encodeToString(ct, Base64.NO_WRAP)
            "$PQ_RELAY_PREFIX$ephemB64:$kemCtB64:$ctB64"
        } finally {
            ParanoiaC4Cipher.zeroize(ephem.privateKey, ecdhSecret, myX.privateKey, xIdSecret, xEpSecret, kem.sharedSecret, envKey)
        }
    }

    fun openPrivateRelayEnvelope(
        encryptedPayload: String,
        partnerEcdhPubBase64: String,
        envelopeId: String,
        mailboxId: String,
        senderTag: String,
        recipientTag: String,
        createdAt: Long,
        fallbackSessionKey: ByteArray
    ): String {
        if (!encryptedPayload.startsWith(PQ_RELAY_PREFIX)) {
            return decryptString(encryptedPayload, fallbackSessionKey)
        }
        val parts = encryptedPayload.removePrefix(PQ_RELAY_PREFIX).split(':')
        require(parts.size == 3) { "Malformed PQ relay envelope" }
        val ephemB64 = parts[0]
        val kemCtB64 = parts[1]
        val ctB64 = parts[2]

        val partnerPq = getSavedPartnerHybridKeys() ?: error("Partner hybrid PQ keys missing")
        val ephemPub = Base64.decode(ephemB64, Base64.NO_WRAP)
        val kemCt = Base64.decode(kemCtB64, Base64.NO_WRAP)
        val ct = Base64.decode(ctB64, Base64.NO_WRAP)

        val ecdhSecret = rawEcdhSecret(partnerEcdhPubBase64)
        val myX = getOrCreateX25519KeyPair()
        val myKem = getOrCreateMlKem768KeyPair()
        val partnerXPub = Base64.decode(partnerPq.x25519PublicKeyBase64, Base64.NO_WRAP)

        val xIdSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(myX.privateKey, partnerXPub)
        val xEpSecret = HybridPostQuantumCrypto.computeX25519SharedSecret(myX.privateKey, ephemPub)
        val kemSecret = HybridPostQuantumCrypto.mlKem768Decapsulate(myKem.privateKey, kemCt)

        val aad = "PQENV1|$envelopeId|$mailboxId|$senderTag|$recipientTag|$createdAt|$ephemB64"
            .toByteArray(Charsets.UTF_8)
        val envKey = HybridPostQuantumCrypto.deriveHybridRootKey2048(
            ecdhP384Secret = ecdhSecret,
            x25519IdentitySecret = xIdSecret,
            x25519EphemeralSecret = xEpSecret,
            mlKem768Secret = kemSecret,
            transcriptInfo = aad
        )
        return try {
            String(ParanoiaC4Cipher.decryptC42048V3(ct, envKey, aad), Charsets.UTF_8)
        } finally {
            ParanoiaC4Cipher.zeroize(ecdhSecret, myX.privateKey, myKem.privateKey, xIdSecret, xEpSecret, kemSecret, envKey)
        }
    }

    fun computeMy15DigitCode(partnerPublicKeyBase64: String): String {
        val kp = getOrCreateIdentityKeyPair()
        val rawSecret = rawEcdhSecret(partnerPublicKeyBase64)
        return try {
            ParanoiaC4Cipher.compute15DigitVerificationCode(rawSecret, kp.public.encoded)
        } finally {
            ParanoiaC4Cipher.zeroize(rawSecret)
        }
    }

    fun computePartner15DigitCode(partnerPublicKeyBase64: String): String {
        val partnerPubBytes = Base64.decode(partnerPublicKeyBase64, Base64.NO_WRAP)
        val rawSecret = rawEcdhSecret(partnerPublicKeyBase64)
        return try {
            ParanoiaC4Cipher.compute15DigitVerificationCode(rawSecret, partnerPubBytes)
        } finally {
            ParanoiaC4Cipher.zeroize(rawSecret)
        }
    }

    fun normalizeDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val digit = Character.digit(ch, 10)
            if (digit in 0..9) {
                sb.append(('0'.code + digit).toChar())
            }
        }
        return sb.toString()
    }

    fun verifyPartner15DigitCode(partnerPublicKeyBase64: String, userEntered: String): Boolean {
        val normalized = normalizeDigits(userEntered)
        if (normalized.length != 15) return false
        val expected = computePartner15DigitCode(partnerPublicKeyBase64)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.US_ASCII),
            normalized.toByteArray(Charsets.US_ASCII)
        )
    }

    fun encryptBytes(plaintext: ByteArray, sessionKey: ByteArray): ByteArray {
        return ParanoiaC4Cipher.encryptC42048(plaintext, sessionKey, random)
    }

    fun decryptBytes(payload: ByteArray, sessionKey: ByteArray): ByteArray {
        return ParanoiaC4Cipher.decryptC42048(payload, sessionKey)
    }

    fun encryptString(text: String, sessionKey: ByteArray): String {
        val enc = encryptBytes(text.toByteArray(Charsets.UTF_8), sessionKey)
        return Base64.encodeToString(enc, Base64.NO_WRAP)
    }

    fun decryptString(base64Payload: String, sessionKey: ByteArray): String {
        val raw = Base64.decode(base64Payload, Base64.NO_WRAP)
        return String(decryptBytes(raw, sessionKey), Charsets.UTF_8)
    }

    /**
     * Encrypts a .baynana backup archive using BYN3:
     * PBKDF2-HMAC-SHA512 (210,000 iterations, 32-byte salt) + HKDF-SHA512 (2048-bit key)
     * + Paranoia C4V3-2048 with bound salt/iteration AAD.
     *
     * Older BYN2 and BYN1 archives remain fully supported in [decryptBackupWithPassword].
     */
    fun encryptBackupWithPassword(plaintext: ByteArray, password: String): ByteArray {
        val salt = ByteArray(32)
        random.nextBytes(salt)
        val iterations = BYN3_PBKDF2_ITERATIONS
        val masterKey2048 = deriveBackupKey2048V3(password, salt, iterations)
        val aad = buildByn3Aad(salt, iterations)
        return try {
            val encrypted = ParanoiaC4Cipher.encryptC42048V3(plaintext, masterKey2048, aad, random)
            ByteBuffer.allocate(4 + 4 + salt.size + encrypted.size)
                .put("BYN3".toByteArray(Charsets.US_ASCII))
                .putInt(iterations)
                .put(salt)
                .put(encrypted)
                .array()
        } finally {
            ParanoiaC4Cipher.zeroize(masterKey2048)
        }
    }

    fun decryptBackupWithPassword(archive: ByteArray, password: String): ByteArray {
        require(archive.size > 28) { "Corrupt backup file" }
        val header = String(archive.copyOfRange(0, 4), Charsets.US_ASCII)
        return when (header) {
            "BYN3" -> {
                require(archive.size > 40) { "Corrupt BYN3 backup file" }
                val iterations = ByteBuffer.wrap(archive, 4, 4).int
                require(iterations in 100_000..1_000_000) { "Invalid BYN3 KDF iteration count" }
                val salt = archive.copyOfRange(8, 40)
                val payload = archive.copyOfRange(40, archive.size)
                val key2048 = deriveBackupKey2048V3(password, salt, iterations)
                val aad = buildByn3Aad(salt, iterations)
                try {
                    ParanoiaC4Cipher.decryptC42048V3(payload, key2048, aad)
                } finally {
                    ParanoiaC4Cipher.zeroize(key2048)
                }
            }
            "BYN2" -> {
                val salt = archive.copyOfRange(4, 28)
                val payload = archive.copyOfRange(28, archive.size)
                val key2048 = deriveBackupKey2048(password, salt)
                try {
                    ParanoiaC4Cipher.decryptC42048(payload, key2048)
                } finally {
                    ParanoiaC4Cipher.zeroize(key2048)
                }
            }
            "BYN1" -> {
                val salt = archive.copyOfRange(4, 20)
                val payload = archive.copyOfRange(20, archive.size)
                val key = pbkdf2("PBKDF2WithHmacSHA256", password, salt, 80_000, 32)
                val iv = payload.copyOfRange(0, 12)
                val ciphertext = payload.copyOfRange(12, payload.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                try {
                    cipher.doFinal(ciphertext)
                } finally {
                    ParanoiaC4Cipher.zeroize(key)
                }
            }
            else -> error("Unsupported backup format")
        }
    }

    private fun buildByn3Aad(salt: ByteArray, iterations: Int): ByteArray {
        val saltHex = salt.joinToString("") { "%02x".format(it) }
        return "BYN3|C4V3-2048|$iterations|$saltHex".toByteArray(Charsets.UTF_8)
    }

    fun savePartnerPublicKey(pubBase64: String?) {
        prefs.edit {
            if (pubBase64 == null) {
                remove(KEY_PARTNER_PUBLIC)
                remove(KEY_PARTNER_X25519_PUB)
                remove(KEY_PARTNER_MLKEM_PUB)
                remove(KEY_PARTNER_ED25519_PUB)
            } else {
                putString(KEY_PARTNER_PUBLIC, pubBase64)
            }
        }
    }

    fun savePartnerHybridKeys(
        x25519PubBase64: String?,
        mlKemPubBase64: String?,
        ed25519PubBase64: String?
    ) {
        if (x25519PubBase64.isNullOrBlank() || mlKemPubBase64.isNullOrBlank() || ed25519PubBase64.isNullOrBlank()) return
        prefs.edit {
            putString(KEY_PARTNER_X25519_PUB, x25519PubBase64)
            putString(KEY_PARTNER_MLKEM_PUB, mlKemPubBase64)
            putString(KEY_PARTNER_ED25519_PUB, ed25519PubBase64)
        }
    }

    fun getSavedPartnerHybridKeys(): PartnerHybridPublicKeys? {
        val x = prefs.getString(KEY_PARTNER_X25519_PUB, null)
        val kem = prefs.getString(KEY_PARTNER_MLKEM_PUB, null)
        val ed = prefs.getString(KEY_PARTNER_ED25519_PUB, null)
        return if (!x.isNullOrBlank() && !kem.isNullOrBlank() && !ed.isNullOrBlank()) {
            PartnerHybridPublicKeys(x, kem, ed)
        } else null
    }

    fun getSavedPartnerPublicKey(): String? = prefs.getString(KEY_PARTNER_PUBLIC, null)

    fun savePendingUnpairPartnerKey(pubBase64: String?) {
        prefs.edit {
            if (pubBase64.isNullOrBlank()) remove(KEY_PENDING_UNPAIR_PARTNER_PUBLIC)
            else putString(KEY_PENDING_UNPAIR_PARTNER_PUBLIC, pubBase64)
        }
    }

    fun getPendingUnpairPartnerKey(): String? = prefs.getString(KEY_PENDING_UNPAIR_PARTNER_PUBLIC, null)

    fun isSamePublicKeyConstantTime(a: String?, b: String?): Boolean {
        if (a.isNullOrBlank() || b.isNullOrBlank()) return false
        return MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
    }

    fun computeRelayMailboxId(partnerPublicKeyBase64: String): String {
        val kp = getOrCreateIdentityKeyPair()
        val partnerBytes = Base64.decode(partnerPublicKeyBase64, Base64.NO_WRAP)
        val ordered = sortPairBytes(kp.public.encoded, partnerBytes)
        val digest = MessageDigest.getInstance("SHA-256").digest(
            "baynana-relay-mailbox:".toByteArray(Charsets.UTF_8) + ordered
        )
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun computeRelayTag(publicKeyBase64: String): String {
        val bytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
        val digest = MessageDigest.getInstance("SHA-256").digest(
            "baynana-relay-tag:".toByteArray(Charsets.UTF_8) + bytes
        )
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    @Synchronized
    fun savePrivateRelayToken(token: String) {
        val clean = token.trim()
        prefs.edit {
            if (clean.isEmpty()) {
                remove(KEY_PRIVATE_RELAY_TOKEN_WRAPPED)
            } else {
                val raw = clean.toByteArray(Charsets.UTF_8)
                val wrapped = wrapWithKeystore(raw)
                ParanoiaC4Cipher.zeroize(raw)
                putString(KEY_PRIVATE_RELAY_TOKEN_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            }
        }
    }

    @Synchronized
    fun getPrivateRelayToken(): String {
        val wrappedStr = prefs.getString(KEY_PRIVATE_RELAY_TOKEN_WRAPPED, null) ?: return ""
        return runCatching {
            val wrapped = Base64.decode(wrappedStr, Base64.NO_WRAP)
            val raw = unwrapWithKeystore(wrapped, migrateKey = KEY_PRIVATE_RELAY_TOKEN_WRAPPED)
            val text = String(raw, Charsets.UTF_8)
            ParanoiaC4Cipher.zeroize(raw)
            text
        }.getOrDefault("")
    }

    @Synchronized
    fun savePinHash(pin: String) {
        val salt = ByteArray(16)
        random.nextBytes(salt)
        val hash = pbkdf2("PBKDF2WithHmacSHA512", pin, salt, 60_000, 64)
        prefs.edit {
            putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            remove(KEY_PIN_FAILED_COUNT)
            remove(KEY_PIN_LOCKOUT_UNTIL)
        }
    }

    @Synchronized
    fun clearPinHash() {
        prefs.edit {
            remove(KEY_PIN_SALT)
            remove(KEY_PIN_HASH)
            remove(KEY_PIN_FAILED_COUNT)
            remove(KEY_PIN_LOCKOUT_UNTIL)
        }
    }

    @Synchronized
    fun clearAllCryptoData(
        preservePendingUnpairPartnerKey: String? = null,
        wipeDatabaseKey: Boolean = false
    ) {
        val preservedDbKey = if (!wipeDatabaseKey) prefs.getString(KEY_DB_KEY_WRAPPED, null) else null
        prefs.edit {
            clear()
            if (!preservePendingUnpairPartnerKey.isNullOrBlank()) {
                putString(KEY_PENDING_UNPAIR_PARTNER_PUBLIC, preservePendingUnpairPartnerKey)
            }
            if (!preservedDbKey.isNullOrBlank()) {
                putString(KEY_DB_KEY_WRAPPED, preservedDbKey)
            }
        }
    }

    @Synchronized
    fun getPinLockoutRemainingMs(): Long {
        val until = prefs.getLong(KEY_PIN_LOCKOUT_UNTIL, 0L)
        val remaining = until - System.currentTimeMillis()
        return if (remaining > 0L) remaining else 0L
    }

    @Synchronized
    fun resetPinLockout() {
        prefs.edit {
            remove(KEY_PIN_FAILED_COUNT)
            remove(KEY_PIN_LOCKOUT_UNTIL)
        }
    }

    fun hasPinSet(): Boolean = prefs.getString(KEY_PIN_HASH, null) != null

    @Synchronized
    fun verifyPin(pin: String): Boolean {
        if (getPinLockoutRemainingMs() > 0L) return false
        val saltStr = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val hashStr = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val salt = Base64.decode(saltStr, Base64.NO_WRAP)
        val expected = Base64.decode(hashStr, Base64.NO_WRAP)
        val algo = if (expected.size == 64) "PBKDF2WithHmacSHA512" else "PBKDF2WithHmacSHA256"
        val iters = if (expected.size == 64) 60_000 else 20_000
        val actual = pbkdf2(algo, pin, salt, iters, expected.size)
        val matched = MessageDigest.isEqual(expected, actual)
        if (matched) {
            resetPinLockout()
            return true
        }
        val fails = prefs.getInt(KEY_PIN_FAILED_COUNT, 0) + 1
        prefs.edit {
            putInt(KEY_PIN_FAILED_COUNT, fails)
            if (fails >= 5) {
                val batches = ((fails - 5) / 5).coerceAtMost(4)
                val lockMs = (30_000L shl batches).coerceAtMost(300_000L)
                putLong(KEY_PIN_LOCKOUT_UNTIL, System.currentTimeMillis() + lockMs)
            }
        }
        return false
    }

    private fun deriveBackupKey2048V3(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val baseKey = pbkdf2("PBKDF2WithHmacSHA512", password, salt, iterations, 64)
        return try {
            ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = baseKey,
                salt = salt,
                info = "Baynana-Backup-C4V3-2048".toByteArray(Charsets.UTF_8),
                length = ParanoiaC4Cipher.MASTER_KEY_BYTES
            )
        } finally {
            ParanoiaC4Cipher.zeroize(baseKey)
        }
    }

    private fun deriveBackupKey2048(password: String, salt: ByteArray): ByteArray {
        val baseKey = pbkdf2("PBKDF2WithHmacSHA512", password, salt, 120_000, 64)
        return try {
            ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = baseKey,
                salt = salt,
                info = "Baynana-Backup-C4-2048".toByteArray(Charsets.UTF_8),
                length = ParanoiaC4Cipher.MASTER_KEY_BYTES
            )
        } finally {
            ParanoiaC4Cipher.zeroize(baseKey)
        }
    }

    private fun pbkdf2(algorithm: String, password: String, salt: ByteArray, iterations: Int, bytes: Int): ByteArray {
        val factory = SecretKeyFactory.getInstance(algorithm)
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, bytes * 8)
        return factory.generateSecret(spec).encoded
    }

    private fun sortPairBytes(a: ByteArray, b: ByteArray): ByteArray {
        val aStr = Base64.encodeToString(a, Base64.NO_WRAP)
        val bStr = Base64.encodeToString(b, Base64.NO_WRAP)
        return if (aStr <= bStr) a + b else b + a
    }

    private fun isRobolectricRuntime(): Boolean {
        return Build.FINGERPRINT.equals("robolectric", ignoreCase = true)
    }

    private fun getOrCreateKeystoreKey(forceRecreate: Boolean = false): SecretKey? {
        if (isRobolectricRuntime()) return null
        return runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (forceRecreate) {
                runCatching { ks.deleteEntry(KEYSTORE_ALIAS) }
            } else {
                val existing = ks.getKey(KEYSTORE_ALIAS, null) as? SecretKey
                if (existing != null) return existing
            }
            KeyGeneratorHelper.createAesGcmKey(KEYSTORE_ALIAS)
        }.getOrNull()
    }

    private fun getInMemoryTestWrapKey(): SecretKey {
        val existing = inMemoryTestWrapKey
        if (existing != null) return existing
        val keyBytes = ByteArray(32).also { random.nextBytes(it) }
        val key = SecretKeySpec(keyBytes, "AES")
        inMemoryTestWrapKey = key
        return key
    }

    private fun getLegacySoftwareWrapKeyOrNull(): SecretKey? {
        val existing = prefs.getString(KEY_FALLBACK_WRAP, null) ?: return null
        val raw = runCatching { Base64.decode(existing, Base64.NO_WRAP) }.getOrNull()
            ?.takeIf { it.size == 32 } ?: return null
        return SecretKeySpec(raw, "AES")
    }

    private fun wrapWithKeystore(raw: ByteArray): ByteArray {
        val ksKey = getOrCreateKeystoreKey() ?: getOrCreateKeystoreKey(forceRecreate = true)
        if (ksKey != null) {
            val attempt = runCatching {
                encryptWithWrapKey(ksKey, WRAP_VERSION_KS, raw)
            }.getOrElse {
                val recreated = getOrCreateKeystoreKey(forceRecreate = true)
                    ?: throw SecurityException("Android Keystore unavailable")
                encryptWithWrapKey(recreated, WRAP_VERSION_KS, raw)
            }
            isHardwareKeystoreActive = true
            return attempt
        }

        // Strict hardening: NEVER store a plaintext fallback wrapping key in SharedPreferences on Android devices.
        // Only Robolectric JVM unit tests (no AndroidKeyStore daemon) use an ephemeral in-memory wrap key.
        if (isRobolectricRuntime()) {
            return encryptWithWrapKey(getInMemoryTestWrapKey(), WRAP_VERSION_TEST_MEM, raw)
        }
        throw SecurityException("Hardware/OS AndroidKeyStore is required to protect secret keys")
    }

    private fun encryptWithWrapKey(key: SecretKey, version: Byte, raw: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val enc = cipher.doFinal(raw)
        return ByteBuffer.allocate(2 + iv.size + enc.size)
            .put(version)
            .put(iv.size.toByte())
            .put(iv)
            .put(enc)
            .array()
    }

    private fun unwrapWithKeystore(wrapped: ByteArray, migrateKey: String? = null): ByteArray {
        require(wrapped.size > 4) { "Invalid wrapped key" }
        val first = wrapped[0]
        if (first == WRAP_VERSION_TEST_MEM && isRobolectricRuntime()) {
            val ivLen = wrapped[1].toInt() and 0xFF
            val iv = wrapped.copyOfRange(2, 2 + ivLen)
            val enc = wrapped.copyOfRange(2 + ivLen, wrapped.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getInMemoryTestWrapKey(), GCMParameterSpec(128, iv))
            return cipher.doFinal(enc)
        }
        if (first == WRAP_VERSION_SOFT) {
            val legacyKey = getLegacySoftwareWrapKeyOrNull() ?: error("Legacy software wrap key missing")
            val ivLen = wrapped[1].toInt() and 0xFF
            val iv = wrapped.copyOfRange(2, 2 + ivLen)
            val enc = wrapped.copyOfRange(2 + ivLen, wrapped.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, legacyKey, GCMParameterSpec(128, iv))
            val plain = cipher.doFinal(enc)
            // Seamless security upgrade: migrate legacy software-wrapped key into Android Keystore
            if (migrateKey != null && !isRobolectricRuntime()) {
                runCatching {
                    val upgraded = wrapWithKeystore(plain)
                    prefs.edit {
                        putString(migrateKey, Base64.encodeToString(upgraded, Base64.NO_WRAP))
                    }
                    cleanupLegacySoftwareKeyIfUnused()
                }
            }
            return plain
        }
        if (first == WRAP_VERSION_KS) {
            val key = getOrCreateKeystoreKey() ?: error("Keystore unavailable")
            val ivLen = wrapped[1].toInt() and 0xFF
            val iv = wrapped.copyOfRange(2, 2 + ivLen)
            val enc = wrapped.copyOfRange(2 + ivLen, wrapped.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return cipher.doFinal(enc)
        }
        // Legacy format (first byte was ivLen, typically 12)
        val key = getOrCreateKeystoreKey() ?: error("Keystore unavailable")
        val ivLen = wrapped[0].toInt() and 0xFF
        val iv = wrapped.copyOfRange(1, 1 + ivLen)
        val enc = wrapped.copyOfRange(1 + ivLen, wrapped.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(enc)
    }

    private fun cleanupLegacySoftwareKeyIfUnused() {
        val candidateKeys = listOf(
            KEY_PRIVATE_WRAPPED,
            KEY_PRIVATE_RELAY_TOKEN_WRAPPED,
            KEY_DB_KEY_WRAPPED,
            KEY_X25519_PRIV_WRAPPED,
            KEY_MLKEM_PRIV_WRAPPED,
            KEY_ED25519_PRIV_WRAPPED
        )
        val anyLegacy = candidateKeys.any { prefKey ->
            val v = prefs.getString(prefKey, null) ?: return@any false
            runCatching { Base64.decode(v, Base64.NO_WRAP).firstOrNull() == WRAP_VERSION_SOFT }.getOrDefault(false)
        }
        if (!anyLegacy) {
            prefs.edit { remove(KEY_FALLBACK_WRAP) }
        }
    }

    private object KeyGeneratorHelper {
        fun createAesGcmKey(alias: String): SecretKey {
            val kg = javax.crypto.KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                ANDROID_KEYSTORE
            )
            kg.init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .build()
            )
            return kg.generateKey()
        }
    }

    companion object {
        private const val PREFS_NAME = "baynana_crypto_prefs"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "baynana_identity_wrap_key"
        private const val WRAP_VERSION_KS: Byte = 0x51
        private const val WRAP_VERSION_SOFT: Byte = 0x52 // Read-only legacy migration
        private const val WRAP_VERSION_TEST_MEM: Byte = 0x53 // Robolectric JVM only
        private const val PQ_RELAY_PREFIX = "PQENV1:"

        private const val KEY_PUBLIC = "identity_pub"
        private const val KEY_PRIVATE_WRAPPED = "identity_priv_wrapped"
        private const val KEY_X25519_PUB = "identity_x25519_pub"
        private const val KEY_X25519_PRIV_WRAPPED = "identity_x25519_priv_wrapped"
        private const val KEY_MLKEM_PUB = "identity_mlkem768_pub"
        private const val KEY_MLKEM_PRIV_WRAPPED = "identity_mlkem768_priv_wrapped"
        private const val KEY_ED25519_PUB = "identity_ed25519_pub"
        private const val KEY_ED25519_PRIV_WRAPPED = "identity_ed25519_priv_wrapped"
        private const val KEY_DB_KEY_WRAPPED = "db_sqlcipher_key_wrapped"
        private const val KEY_FALLBACK_WRAP = "identity_soft_wrap"

        private const val KEY_PARTNER_PUBLIC = "partner_pub"
        private const val KEY_PARTNER_X25519_PUB = "partner_x25519_pub"
        private const val KEY_PARTNER_MLKEM_PUB = "partner_mlkem768_pub"
        private const val KEY_PARTNER_ED25519_PUB = "partner_ed25519_pub"
        private const val KEY_PENDING_UNPAIR_PARTNER_PUBLIC = "pending_unpair_partner_pub"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_FAILED_COUNT = "pin_failed_count"
        private const val KEY_PIN_LOCKOUT_UNTIL = "pin_lockout_until"
        private const val KEY_PRIVATE_RELAY_TOKEN_WRAPPED = "private_relay_token_wrapped"

        const val BYN3_PBKDF2_ITERATIONS = 210_000
    }
}
