package com.example.core.crypto

import java.math.BigInteger
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Paranoia C4-2048 Authenticated Multi-Cipher Cascade Engine.
 *
 * Uses a 2048-bit (256-byte) HKDF-SHA512 derived master key schedule split across:
 * 1) ChaCha20-256 (RFC 8439 pure-Kotlin stream cipher, compatible with Android API 24..36+)
 * 2) AES-256-CTR (symmetric block stream layer)
 * 3) AES-256-GCM (authenticated encryption with AAD header binding)
 * 4) Encrypt-then-MAC HMAC-SHA512 (constant-time verification prior to any decryption)
 */
object ParanoiaC4Cipher {

    const val MASTER_KEY_BYTES = 256 // 2048 bits
    private const val MAGIC_C4 = "C4V2"
    private const val MAGIC_C4_V3 = "C4V3"
    private const val NONCE_CHACHA_LEN = 12
    private const val IV_CTR_LEN = 16
    private const val IV_GCM_LEN = 12
    private const val HMAC_SHA512_LEN = 64
    private val AAD_BYTES = "BAYNANA-PARANOIA-C4-2048".toByteArray(Charsets.UTF_8)
    private val V3_KEY_SALT = "BAYNANA-PARANOIA-C4-2048-V3".toByteArray(Charsets.UTF_8)

    fun zeroize(vararg buffers: ByteArray?) {
        for (buf in buffers) {
            if (buf != null) {
                buf.fill(0)
            }
        }
    }

    fun hkdfSha512Expand(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = MASTER_KEY_BYTES): ByteArray {
        val extractMac = Mac.getInstance("HmacSHA512")
        extractMac.init(SecretKeySpec(salt, "HmacSHA512"))
        val prk = extractMac.doFinal(ikm)

        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        try {
            while (offset < length) {
                val expandMac = Mac.getInstance("HmacSHA512")
                expandMac.init(SecretKeySpec(prk, "HmacSHA512"))
                expandMac.update(t)
                expandMac.update(info)
                expandMac.update(counter.toByte())
                t = expandMac.doFinal()
                val copyLen = minOf(t.size, length - offset)
                System.arraycopy(t, 0, result, offset, copyLen)
                offset += copyLen
                counter++
            }
        } finally {
            zeroize(prk, t)
        }
        return result
    }

    /**
     * C4V3: Paranoia C4-2048 with caller-bound dynamic AAD authenticated in BOTH AES-256-GCM
     * and the outer Encrypt-then-MAC HMAC-SHA512 tag (verified in constant time before decryption).
     */
    fun encryptC42048V3(
        plaintext: ByteArray,
        masterKey2048: ByteArray,
        aad: ByteArray,
        random: SecureRandom = SecureRandom()
    ): ByteArray {
        require(masterKey2048.size >= MASTER_KEY_BYTES) { "Expected 2048-bit master key" }

        val keys = deriveRoundSubkeys(masterKey2048, V3_KEY_SALT)
        val nonceChaCha = ByteArray(NONCE_CHACHA_LEN).also { random.nextBytes(it) }
        val ivCtr = ByteArray(IV_CTR_LEN).also { random.nextBytes(it) }
        val ivGcm = ByteArray(IV_GCM_LEN).also { random.nextBytes(it) }

        try {
            // Layer 1: ChaCha20-256
            val layer1 = chacha20Xor(keys.kChaCha, nonceChaCha, 1, plaintext)

            // Layer 2: AES-256-CTR
            val ctrCipher = Cipher.getInstance("AES/CTR/NoPadding")
            ctrCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys.kAesCtr, "AES"), IvParameterSpec(ivCtr))
            val layer2 = ctrCipher.doFinal(layer1)
            zeroize(layer1)

            // Layer 3: AES-256-GCM with dynamic AAD bound to metadata/ratchet header
            val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding")
            gcmCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys.kAesGcm, "AES"), GCMParameterSpec(128, ivGcm))
            gcmCipher.updateAAD(aad)
            val layer3 = gcmCipher.doFinal(layer2)
            zeroize(layer2)

            // Assemble authenticated body
            val headerAndCipher = ByteBuffer.allocate(4 + NONCE_CHACHA_LEN + IV_CTR_LEN + IV_GCM_LEN + layer3.size)
                .put(MAGIC_C4_V3.toByteArray(Charsets.US_ASCII))
                .put(nonceChaCha)
                .put(ivCtr)
                .put(ivGcm)
                .put(layer3)
                .array()

            // Layer 4: EtM HMAC-SHA512 over header + ciphertext + length-prefixed AAD
            val mac = Mac.getInstance("HmacSHA512")
            mac.init(SecretKeySpec(keys.kMac, "HmacSHA512"))
            mac.update(headerAndCipher)
            mac.update(ByteBuffer.allocate(4).putInt(aad.size).array())
            mac.update(aad)
            val tag = mac.doFinal()

            return ByteBuffer.allocate(headerAndCipher.size + tag.size)
                .put(headerAndCipher)
                .put(tag)
                .array()
        } finally {
            zeroize(keys.kChaCha, keys.kAesCtr, keys.kAesGcm, keys.kMac)
        }
    }

    fun decryptC42048V3(
        payload: ByteArray,
        masterKey2048: ByteArray,
        aad: ByteArray
    ): ByteArray {
        require(masterKey2048.size >= MASTER_KEY_BYTES) { "Expected 2048-bit master key" }
        val minSize = 4 + NONCE_CHACHA_LEN + IV_CTR_LEN + IV_GCM_LEN + 16 + HMAC_SHA512_LEN
        require(payload.size >= minSize) { "Truncated C4V3-2048 payload" }

        val keys = deriveRoundSubkeys(masterKey2048, V3_KEY_SALT)
        try {
            val macOffset = payload.size - HMAC_SHA512_LEN
            val headerAndCipher = payload.copyOfRange(0, macOffset)
            val providedTag = payload.copyOfRange(macOffset, payload.size)

            // Verify EtM HMAC-SHA512 in constant time BEFORE decrypting anything
            val mac = Mac.getInstance("HmacSHA512")
            mac.init(SecretKeySpec(keys.kMac, "HmacSHA512"))
            mac.update(headerAndCipher)
            mac.update(ByteBuffer.allocate(4).putInt(aad.size).array())
            mac.update(aad)
            val expectedTag = mac.doFinal()
            require(MessageDigest.isEqual(expectedTag, providedTag)) { "Authentication tag mismatch (C4V3)" }

            val magic = String(headerAndCipher.copyOfRange(0, 4), Charsets.US_ASCII)
            require(magic == MAGIC_C4_V3) { "Unsupported C4V3 cipher header" }

            var idx = 4
            val nonceChaCha = headerAndCipher.copyOfRange(idx, idx + NONCE_CHACHA_LEN)
            idx += NONCE_CHACHA_LEN
            val ivCtr = headerAndCipher.copyOfRange(idx, idx + IV_CTR_LEN)
            idx += IV_CTR_LEN
            val ivGcm = headerAndCipher.copyOfRange(idx, idx + IV_GCM_LEN)
            idx += IV_GCM_LEN
            val layer3 = headerAndCipher.copyOfRange(idx, headerAndCipher.size)

            // Unwrap Layer 3: AES-256-GCM with dynamic AAD
            val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding")
            gcmCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.kAesGcm, "AES"), GCMParameterSpec(128, ivGcm))
            gcmCipher.updateAAD(aad)
            val layer2 = gcmCipher.doFinal(layer3)

            // Unwrap Layer 2: AES-256-CTR
            val ctrCipher = Cipher.getInstance("AES/CTR/NoPadding")
            ctrCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.kAesCtr, "AES"), IvParameterSpec(ivCtr))
            val layer1 = ctrCipher.doFinal(layer2)
            zeroize(layer2)

            // Unwrap Layer 1: ChaCha20-256
            return try {
                chacha20Xor(keys.kChaCha, nonceChaCha, 1, layer1)
            } finally {
                zeroize(layer1)
            }
        } finally {
            zeroize(keys.kChaCha, keys.kAesCtr, keys.kAesGcm, keys.kMac)
        }
    }

    fun decryptC42048Auto(
        payload: ByteArray,
        masterKey2048: ByteArray,
        aad: ByteArray
    ): ByteArray {
        require(payload.size >= 4) { "Truncated C4 payload" }
        val magic = String(payload.copyOfRange(0, 4), Charsets.US_ASCII)
        return when (magic) {
            MAGIC_C4_V3 -> decryptC42048V3(payload, masterKey2048, aad)
            MAGIC_C4 -> decryptC42048(payload, masterKey2048)
            else -> throw IllegalArgumentException("Unsupported cipher header")
        }
    }

    fun encryptC42048(plaintext: ByteArray, masterKey2048: ByteArray, random: SecureRandom = SecureRandom()): ByteArray {
        require(masterKey2048.size >= MASTER_KEY_BYTES) { "Expected 2048-bit master key" }

        val keys = deriveRoundSubkeys(masterKey2048, AAD_BYTES)
        val nonceChaCha = ByteArray(NONCE_CHACHA_LEN).also { random.nextBytes(it) }
        val ivCtr = ByteArray(IV_CTR_LEN).also { random.nextBytes(it) }
        val ivGcm = ByteArray(IV_GCM_LEN).also { random.nextBytes(it) }

        try {
            // Layer 1: ChaCha20-256
            val layer1 = chacha20Xor(keys.kChaCha, nonceChaCha, 1, plaintext)

            // Layer 2: AES-256-CTR
            val ctrCipher = Cipher.getInstance("AES/CTR/NoPadding")
            ctrCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys.kAesCtr, "AES"), IvParameterSpec(ivCtr))
            val layer2 = ctrCipher.doFinal(layer1)
            zeroize(layer1)

            // Layer 3: AES-256-GCM
            val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding")
            gcmCipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(keys.kAesGcm, "AES"), GCMParameterSpec(128, ivGcm))
            gcmCipher.updateAAD(AAD_BYTES)
            val layer3 = gcmCipher.doFinal(layer2)
            zeroize(layer2)

            // Assemble authenticated body
            val headerAndCipher = ByteBuffer.allocate(4 + NONCE_CHACHA_LEN + IV_CTR_LEN + IV_GCM_LEN + layer3.size)
                .put(MAGIC_C4.toByteArray(Charsets.US_ASCII))
                .put(nonceChaCha)
                .put(ivCtr)
                .put(ivGcm)
                .put(layer3)
                .array()

            // Layer 4: EtM HMAC-SHA512
            val mac = Mac.getInstance("HmacSHA512")
            mac.init(SecretKeySpec(keys.kMac, "HmacSHA512"))
            val tag = mac.doFinal(headerAndCipher)

            return ByteBuffer.allocate(headerAndCipher.size + tag.size)
                .put(headerAndCipher)
                .put(tag)
                .array()
        } finally {
            zeroize(keys.kChaCha, keys.kAesCtr, keys.kAesGcm, keys.kMac)
        }
    }

    fun decryptC42048(payload: ByteArray, masterKey2048: ByteArray): ByteArray {
        require(masterKey2048.size >= MASTER_KEY_BYTES) { "Expected 2048-bit master key" }
        val minSize = 4 + NONCE_CHACHA_LEN + IV_CTR_LEN + IV_GCM_LEN + 16 + HMAC_SHA512_LEN
        require(payload.size >= minSize) { "Truncated C4-2048 payload" }

        val keys = deriveRoundSubkeys(masterKey2048, AAD_BYTES)
        try {
            val macOffset = payload.size - HMAC_SHA512_LEN
            val headerAndCipher = payload.copyOfRange(0, macOffset)
            val providedTag = payload.copyOfRange(macOffset, payload.size)

            // Verify EtM HMAC-SHA512 in constant time BEFORE decrypting anything
            val mac = Mac.getInstance("HmacSHA512")
            mac.init(SecretKeySpec(keys.kMac, "HmacSHA512"))
            val expectedTag = mac.doFinal(headerAndCipher)
            require(MessageDigest.isEqual(expectedTag, providedTag)) { "Authentication tag mismatch" }

            val magic = String(headerAndCipher.copyOfRange(0, 4), Charsets.US_ASCII)
            require(magic == MAGIC_C4) { "Unsupported cipher header" }

            var idx = 4
            val nonceChaCha = headerAndCipher.copyOfRange(idx, idx + NONCE_CHACHA_LEN)
            idx += NONCE_CHACHA_LEN
            val ivCtr = headerAndCipher.copyOfRange(idx, idx + IV_CTR_LEN)
            idx += IV_CTR_LEN
            val ivGcm = headerAndCipher.copyOfRange(idx, idx + IV_GCM_LEN)
            idx += IV_GCM_LEN
            val layer3 = headerAndCipher.copyOfRange(idx, headerAndCipher.size)

            // Unwrap Layer 3: AES-256-GCM
            val gcmCipher = Cipher.getInstance("AES/GCM/NoPadding")
            gcmCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.kAesGcm, "AES"), GCMParameterSpec(128, ivGcm))
            gcmCipher.updateAAD(AAD_BYTES)
            val layer2 = gcmCipher.doFinal(layer3)

            // Unwrap Layer 2: AES-256-CTR
            val ctrCipher = Cipher.getInstance("AES/CTR/NoPadding")
            ctrCipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keys.kAesCtr, "AES"), IvParameterSpec(ivCtr))
            val layer1 = ctrCipher.doFinal(layer2)
            zeroize(layer2)

            // Unwrap Layer 1: ChaCha20-256
            return try {
                chacha20Xor(keys.kChaCha, nonceChaCha, 1, layer1)
            } finally {
                zeroize(layer1)
            }
        } finally {
            zeroize(keys.kChaCha, keys.kAesCtr, keys.kAesGcm, keys.kMac)
        }
    }

    fun compute15DigitVerificationCode(
        sharedSecret: ByteArray,
        targetPublicKeyEncoded: ByteArray
    ): String {
        val mac = Mac.getInstance("HmacSHA512")
        mac.init(SecretKeySpec(sharedSecret, "HmacSHA512"))
        mac.update("BAYNANA-SAS-15-v2|".toByteArray(Charsets.UTF_8))
        val digest = mac.doFinal(targetPublicKeyEncoded)
        val mod = BigInteger.TEN.pow(15)
        val value = BigInteger(1, digest.copyOfRange(0, 16)).mod(mod)
        return value.toString().padStart(15, '0')
    }

    private data class CascadeSubkeys(
        val kChaCha: ByteArray,
        val kAesCtr: ByteArray,
        val kAesGcm: ByteArray,
        val kMac: ByteArray
    )

    private fun deriveRoundSubkeys(masterKey2048: ByteArray, salt: ByteArray): CascadeSubkeys {
        // Mix all 2048 bits via domain-separated HKDF-SHA512 so every bit contributes to every layer
        val expanded = hkdfSha512Expand(
            ikm = masterKey2048,
            salt = salt,
            info = masterKey2048.copyOfRange(160, MASTER_KEY_BYTES),
            length = 160
        )
        return CascadeSubkeys(
            kChaCha = expanded.copyOfRange(0, 32),
            kAesCtr = expanded.copyOfRange(32, 64),
            kAesGcm = expanded.copyOfRange(64, 96),
            kMac = expanded.copyOfRange(96, 160)
        )
    }

    // Pure-Kotlin RFC 8439 ChaCha20 (256-bit key, 96-bit nonce)
    private fun chacha20Xor(key: ByteArray, nonce: ByteArray, initialCounter: Int, input: ByteArray): ByteArray {
        val output = ByteArray(input.size)
        val keyWords = IntArray(8) { i -> littleEndianToInt(key, i * 4) }
        val nonceWords = IntArray(3) { i -> littleEndianToInt(nonce, i * 4) }

        var offset = 0
        var counter = initialCounter
        val block = ByteArray(64)
        while (offset < input.size) {
            chacha20Block(keyWords, counter, nonceWords, block)
            val take = minOf(64, input.size - offset)
            for (i in 0 until take) {
                output[offset + i] = (input[offset + i].toInt() xor block[i].toInt()).toByte()
            }
            offset += take
            counter++
        }
        return output
    }

    private fun chacha20Block(key: IntArray, counter: Int, nonce: IntArray, out: ByteArray) {
        val state = intArrayOf(
            0x61707865, 0x3320646e, 0x79622d32, 0x6b206574,
            key[0], key[1], key[2], key[3],
            key[4], key[5], key[6], key[7],
            counter, nonce[0], nonce[1], nonce[2]
        )
        val working = state.copyOf()
        repeat(10) {
            quarterRound(working, 0, 4, 8, 12)
            quarterRound(working, 1, 5, 9, 13)
            quarterRound(working, 2, 6, 10, 14)
            quarterRound(working, 3, 7, 11, 15)
            quarterRound(working, 0, 5, 10, 15)
            quarterRound(working, 1, 6, 11, 12)
            quarterRound(working, 2, 7, 8, 13)
            quarterRound(working, 3, 4, 9, 14)
        }
        for (i in 0 until 16) {
            val v = working[i] + state[i]
            out[i * 4] = (v and 0xff).toByte()
            out[i * 4 + 1] = ((v ushr 8) and 0xff).toByte()
            out[i * 4 + 2] = ((v ushr 16) and 0xff).toByte()
            out[i * 4 + 3] = ((v ushr 24) and 0xff).toByte()
        }
    }

    private fun quarterRound(x: IntArray, a: Int, b: Int, c: Int, d: Int) {
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 16)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 12)
        x[a] += x[b]; x[d] = Integer.rotateLeft(x[d] xor x[a], 8)
        x[c] += x[d]; x[b] = Integer.rotateLeft(x[b] xor x[c], 7)
    }

    private fun littleEndianToInt(src: ByteArray, offset: Int): Int {
        return (src[offset].toInt() and 0xff) or
            ((src[offset + 1].toInt() and 0xff) shl 8) or
            ((src[offset + 2].toInt() and 0xff) shl 16) or
            ((src[offset + 3].toInt() and 0xff) shl 24)
    }
}
