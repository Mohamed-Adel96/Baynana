package com.example.core.crypto

import android.content.Context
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

class CryptoManager(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val random = SecureRandom()

    @Synchronized
    fun getOrCreateIdentityKeyPair(): KeyPair {
        val existingPub = prefs.getString(KEY_PUBLIC, null)
        val existingPriv = prefs.getString(KEY_PRIVATE_WRAPPED, null)
        if (existingPub != null && existingPriv != null) {
            runCatching {
                val pubBytes = Base64.decode(existingPub, Base64.NO_WRAP)
                val privWrapped = Base64.decode(existingPriv, Base64.NO_WRAP)
                val privBytes = unwrapWithKeystore(privWrapped)
                val kf = KeyFactory.getInstance("EC")
                val pubKey = kf.generatePublic(X509EncodedKeySpec(pubBytes))
                val privKey = kf.generatePrivate(PKCS8EncodedKeySpec(privBytes))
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
        val wrappedPriv = wrapWithKeystore(kp.private.encoded)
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
        return ParanoiaC4Cipher.hkdfSha512Expand(
            ikm = rawSecret,
            salt = "Baynana-C4-2048-E2EE-v2".toByteArray(Charsets.UTF_8),
            info = orderedInfo,
            length = ParanoiaC4Cipher.MASTER_KEY_BYTES
        )
    }

    fun computeMy15DigitCode(partnerPublicKeyBase64: String): String {
        val kp = getOrCreateIdentityKeyPair()
        val rawSecret = rawEcdhSecret(partnerPublicKeyBase64)
        return ParanoiaC4Cipher.compute15DigitVerificationCode(rawSecret, kp.public.encoded)
    }

    fun computePartner15DigitCode(partnerPublicKeyBase64: String): String {
        val partnerPubBytes = Base64.decode(partnerPublicKeyBase64, Base64.NO_WRAP)
        val rawSecret = rawEcdhSecret(partnerPublicKeyBase64)
        return ParanoiaC4Cipher.compute15DigitVerificationCode(rawSecret, partnerPubBytes)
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

    fun encryptBackupWithPassword(plaintext: ByteArray, password: String): ByteArray {
        val salt = ByteArray(24)
        random.nextBytes(salt)
        val masterKey2048 = deriveBackupKey2048(password, salt)
        val encrypted = ParanoiaC4Cipher.encryptC42048(plaintext, masterKey2048, random)
        return ByteBuffer.allocate(4 + salt.size + encrypted.size)
            .put("BYN2".toByteArray(Charsets.US_ASCII))
            .put(salt)
            .put(encrypted)
            .array()
    }

    fun decryptBackupWithPassword(archive: ByteArray, password: String): ByteArray {
        require(archive.size > 28) { "Corrupt backup file" }
        val header = String(archive.copyOfRange(0, 4), Charsets.US_ASCII)
        return when (header) {
            "BYN2" -> {
                val salt = archive.copyOfRange(4, 28)
                val payload = archive.copyOfRange(28, archive.size)
                val key2048 = deriveBackupKey2048(password, salt)
                ParanoiaC4Cipher.decryptC42048(payload, key2048)
            }
            "BYN1" -> {
                val salt = archive.copyOfRange(4, 20)
                val payload = archive.copyOfRange(20, archive.size)
                val key = pbkdf2("PBKDF2WithHmacSHA256", password, salt, 80_000, 32)
                val iv = payload.copyOfRange(0, 12)
                val ciphertext = payload.copyOfRange(12, payload.size)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                cipher.doFinal(ciphertext)
            }
            else -> error("Unsupported backup format")
        }
    }

    fun savePartnerPublicKey(pubBase64: String?) {
        prefs.edit {
            if (pubBase64 == null) remove(KEY_PARTNER_PUBLIC)
            else putString(KEY_PARTNER_PUBLIC, pubBase64)
        }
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
                val wrapped = wrapWithKeystore(clean.toByteArray(Charsets.UTF_8))
                putString(KEY_PRIVATE_RELAY_TOKEN_WRAPPED, Base64.encodeToString(wrapped, Base64.NO_WRAP))
            }
        }
    }

    @Synchronized
    fun getPrivateRelayToken(): String {
        val wrappedStr = prefs.getString(KEY_PRIVATE_RELAY_TOKEN_WRAPPED, null) ?: return ""
        return runCatching {
            val wrapped = Base64.decode(wrappedStr, Base64.NO_WRAP)
            String(unwrapWithKeystore(wrapped), Charsets.UTF_8)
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
    fun clearAllCryptoData(preservePendingUnpairPartnerKey: String? = null) {
        prefs.edit {
            clear()
            if (!preservePendingUnpairPartnerKey.isNullOrBlank()) {
                putString(KEY_PENDING_UNPAIR_PARTNER_PUBLIC, preservePendingUnpairPartnerKey)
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

    private fun deriveBackupKey2048(password: String, salt: ByteArray): ByteArray {
        val baseKey = pbkdf2("PBKDF2WithHmacSHA512", password, salt, 120_000, 64)
        return ParanoiaC4Cipher.hkdfSha512Expand(
            ikm = baseKey,
            salt = salt,
            info = "Baynana-Backup-C4-2048".toByteArray(Charsets.UTF_8),
            length = ParanoiaC4Cipher.MASTER_KEY_BYTES
        )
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

    private fun getOrCreateKeystoreKey(forceRecreate: Boolean = false): SecretKey? {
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

    private fun getOrCreateSoftwareWrapKey(): SecretKey {
        val existing = prefs.getString(KEY_FALLBACK_WRAP, null)
        val raw = if (!existing.isNullOrBlank()) {
            runCatching { Base64.decode(existing, Base64.NO_WRAP) }.getOrNull()
                ?.takeIf { it.size == 32 }
        } else null
        val keyBytes = raw ?: ByteArray(32).also {
            random.nextBytes(it)
            prefs.edit { putString(KEY_FALLBACK_WRAP, Base64.encodeToString(it, Base64.NO_WRAP)) }
        }
        return SecretKeySpec(keyBytes, "AES")
    }

    private fun wrapWithKeystore(raw: ByteArray): ByteArray {
        val ksAttempt = runCatching {
            val key = getOrCreateKeystoreKey() ?: getOrCreateKeystoreKey(forceRecreate = true) ?: error("No KS key")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val iv = cipher.iv
            val enc = cipher.doFinal(raw)
            ByteBuffer.allocate(2 + iv.size + enc.size)
                .put(WRAP_VERSION_KS)
                .put(iv.size.toByte())
                .put(iv)
                .put(enc)
                .array()
        }.getOrElse {
            runCatching {
                val key = getOrCreateKeystoreKey(forceRecreate = true) ?: error("No KS key retry")
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val enc = cipher.doFinal(raw)
                ByteBuffer.allocate(2 + iv.size + enc.size)
                    .put(WRAP_VERSION_KS)
                    .put(iv.size.toByte())
                    .put(iv)
                    .put(enc)
                    .array()
            }.getOrNull()
        }
        if (ksAttempt != null) return ksAttempt

        val softKey = getOrCreateSoftwareWrapKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, softKey)
        val iv = cipher.iv
        val enc = cipher.doFinal(raw)
        return ByteBuffer.allocate(2 + iv.size + enc.size)
            .put(WRAP_VERSION_SOFT)
            .put(iv.size.toByte())
            .put(iv)
            .put(enc)
            .array()
    }

    private fun unwrapWithKeystore(wrapped: ByteArray): ByteArray {
        require(wrapped.size > 4) { "Invalid wrapped key" }
        val first = wrapped[0]
        if (first == WRAP_VERSION_SOFT) {
            val ivLen = wrapped[1].toInt() and 0xFF
            val iv = wrapped.copyOfRange(2, 2 + ivLen)
            val enc = wrapped.copyOfRange(2 + ivLen, wrapped.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSoftwareWrapKey(), GCMParameterSpec(128, iv))
            return cipher.doFinal(enc)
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
        private const val WRAP_VERSION_SOFT: Byte = 0x52
        private const val KEY_PUBLIC = "identity_pub"
        private const val KEY_PRIVATE_WRAPPED = "identity_priv_wrapped"
        private const val KEY_FALLBACK_WRAP = "identity_soft_wrap"
        private const val KEY_PARTNER_PUBLIC = "partner_pub"
        private const val KEY_PENDING_UNPAIR_PARTNER_PUBLIC = "pending_unpair_partner_pub"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_FAILED_COUNT = "pin_failed_count"
        private const val KEY_PIN_LOCKOUT_UNTIL = "pin_lockout_until"
        private const val KEY_PRIVATE_RELAY_TOKEN_WRAPPED = "private_relay_token_wrapped"
    }
}
