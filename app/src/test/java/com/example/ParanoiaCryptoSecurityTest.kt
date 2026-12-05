package com.example

import com.example.core.crypto.ParanoiaC4Cipher
import com.example.core.p2p.HomeCoverSyncPayload
import com.example.core.p2p.ProfileSyncPayload
import com.example.core.p2p.SyncPacket
import com.example.core.p2p.cleanPeerDisplayName
import com.example.core.weather.EgyptLocationsCatalog
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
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

    @Test
    fun syncPayloads_moshiAndParanoiaC4RoundTrip() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val profileAdapter = moshi.adapter(ProfileSyncPayload::class.java)
        val homeCoverAdapter = moshi.adapter(HomeCoverSyncPayload::class.java)
        val packetAdapter = moshi.adapter(SyncPacket::class.java)

        val profile = ProfileSyncPayload(
            displayName = "محمد",
            partnerNickname = "روحي",
            mood = "🥰",
            weather = "☀️",
            locationLabel = "القاهرة، مدينة نصر",
            birthdayEpochDay = 9600L,
            age = 29,
            socialLinksJson = "[]",
            weatherTempC = 26.0,
            weatherCondition = "مشمس",
            avatarBase64 = "QUJDREVGRw=="
        )
        val cover = HomeCoverSyncPayload(
            coverBase64 = "SE9NRQ==",
            preset = 2,
            isReset = false
        )

        val masterKey = ByteArray(256) { ((it * 17) xor 0x5A).toByte() }
        val profileEncrypted = ParanoiaC4Cipher.encryptC42048(
            profileAdapter.toJson(profile).toByteArray(Charsets.UTF_8),
            masterKey
        )
        val coverEncrypted = ParanoiaC4Cipher.encryptC42048(
            homeCoverAdapter.toJson(cover).toByteArray(Charsets.UTF_8),
            masterKey
        )

        val restoredProfile = profileAdapter.fromJson(
            String(ParanoiaC4Cipher.decryptC42048(profileEncrypted, masterKey), Charsets.UTF_8)
        )!!
        val restoredCover = homeCoverAdapter.fromJson(
            String(ParanoiaC4Cipher.decryptC42048(coverEncrypted, masterKey), Charsets.UTF_8)
        )!!

        assertEquals("محمد", restoredProfile.displayName)
        assertEquals(26.0, restoredProfile.weatherTempC)
        assertEquals("QUJDREVGRw==", restoredProfile.avatarBase64)
        assertEquals("SE9NRQ==", restoredCover.coverBase64)
        assertEquals(2, restoredCover.preset)

        val pkt = packetAdapter.fromJson(
            packetAdapter.toJson(SyncPacket(packetId = "p1", type = "E2EE", senderDeviceId = "dev1", encryptedPayload = "enc"))
        )!!
        assertEquals("E2EE", pkt.type)
    }

    @Test
    fun cleanPeerDisplayName_prefersTxtAndStripsAppPrefixAndSuffix() {
        assertEquals("أحمد", cleanPeerDisplayName("Baynana-Device-1234", "أحمد"))
        assertEquals("أحمد", cleanPeerDisplayName("\\216\\163\\216\\173\\217\\133\\216\\175-0421", null))
        assertEquals("Sara", cleanPeerDisplayName("Sara-9821 (2)", null))
        assertEquals("Galaxy S24", cleanPeerDisplayName("Baynana-Galaxy S24-1104", null))
    }
}
