package com.example

import com.example.core.crypto.ParanoiaC4Cipher
import com.example.core.weather.EgyptLocationsCatalog
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.SecureRandom

class ParanoiaCryptoSecurityTest {

    @Test
    fun paranoiaC4_2048Bit_roundTripAndArabicUnicode() {
        val ikm = ByteArray(48).also { SecureRandom().nextBytes(it) }
        val masterKey = ParanoiaC4Cipher.hkdfSha512Expand(
            ikm = ikm,
            salt = "test-salt".toByteArray(),
            info = "test-info".toByteArray(),
            length = ParanoiaC4Cipher.MASTER_KEY_BYTES
        )
        assertEquals(256, masterKey.size)

        val message = "بحبك موت يا روحي 💖 Baynana Paranoia C4-2048".repeat(5).toByteArray(Charsets.UTF_8)
        val encrypted = ParanoiaC4Cipher.encryptC42048(message, masterKey)
        val decrypted = ParanoiaC4Cipher.decryptC42048(encrypted, masterKey)
        assertArrayEquals(message, decrypted)
    }

    @Test(expected = IllegalArgumentException::class)
    fun paranoiaC4_tamperedCiphertextIsRejectedBeforeDecryption() {
        val masterKey = ByteArray(256) { (it * 7 + 3).toByte() }
        val encrypted = ParanoiaC4Cipher.encryptC42048("secret love letter".toByteArray(), masterKey)
        encrypted[encrypted.size / 2] = (encrypted[encrypted.size / 2].toInt() xor 0xFF).toByte()
        ParanoiaC4Cipher.decryptC42048(encrypted, masterKey)
    }

    @Test(expected = IllegalArgumentException::class)
    fun paranoiaC4_wrong2048KeyIsRejected() {
        val keyA = ByteArray(256) { it.toByte() }
        val keyB = ByteArray(256) { (it + 1).toByte() }
        val encrypted = ParanoiaC4Cipher.encryptC42048("private photo".toByteArray(), keyA)
        ParanoiaC4Cipher.decryptC42048(encrypted, keyB)
    }

    @Test
    fun verificationCode15Digit_isDeterministicAndDistinctPerPeerKey() {
        val sharedSecret = ByteArray(48) { (it * 13).toByte() }
        val alicePub = "alice-ecdh-p384-public-key".toByteArray()
        val bobPub = "bob-ecdh-p384-public-key".toByteArray()

        val codeAlice = ParanoiaC4Cipher.compute15DigitVerificationCode(sharedSecret, alicePub)
        val codeAliceAgain = ParanoiaC4Cipher.compute15DigitVerificationCode(sharedSecret, alicePub)
        val codeBob = ParanoiaC4Cipher.compute15DigitVerificationCode(sharedSecret, bobPub)

        assertEquals(15, codeAlice.length)
        assertTrue(codeAlice.all(Char::isDigit))
        assertEquals(codeAlice, codeAliceAgain)
        assertNotEquals(codeAlice, codeBob)
    }

    @Test
    fun egyptLocationsCatalog_containsAll27Governorates() {
        assertEquals(27, EgyptLocationsCatalog.governorates.size)
        val cairoCity = EgyptLocationsCatalog.findCity("القاهرة", "مدينة نصر")
        assertEquals("Nasr City", cairoCity.nameEn)
    }

    @Test
    fun arabicIndicDigits_normalizeAccuratelyToAsciiDigits() {
        val mixedInput = " ١٢٣-٤٥٦ ٧٨٩\u200F٠١٢ ٣٤٥ "
        val normalized = buildString {
            for (ch in mixedInput) {
                val d = Character.digit(ch, 10)
                if (d in 0..9) append(('0'.code + d).toChar())
            }
        }
        assertEquals("123456789012345", normalized)
    }
}
