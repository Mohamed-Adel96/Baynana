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

    @Test
    fun paranoiaC4V3_bindsDynamicAadAndSupportsAutoDispatchWithC4V2() {
        val masterKey = ByteArray(256) { ((it * 31) + 7).toByte() }
        val plaintext = "تشفير ما بعد الكم C4V3 مع ربط AAD 🔒".toByteArray(Charsets.UTF_8)
        val aadGood = "C4V3|sender-1|epoch-99|msg-0".toByteArray(Charsets.UTF_8)
        val aadTampered = "C4V3|sender-1|epoch-99|msg-1".toByteArray(Charsets.UTF_8)

        val v3Cipher = ParanoiaC4Cipher.encryptC42048V3(plaintext, masterKey, aadGood)
        assertArrayEquals(plaintext, ParanoiaC4Cipher.decryptC42048V3(v3Cipher, masterKey, aadGood))
        assertArrayEquals(plaintext, ParanoiaC4Cipher.decryptC42048Auto(v3Cipher, masterKey, aadGood))

        val aadRejected = runCatching {
            ParanoiaC4Cipher.decryptC42048V3(v3Cipher, masterKey, aadTampered)
        }.isFailure
        assertTrue("Tampered AAD must be rejected before decryption", aadRejected)

        val v2Cipher = ParanoiaC4Cipher.encryptC42048(plaintext, masterKey)
        assertArrayEquals(plaintext, ParanoiaC4Cipher.decryptC42048Auto(v2Cipher, masterKey, aadTampered))
    }

    @Test
    fun hybridPostQuantum_mlKem768_x25519_ed25519_roundTripAndSignatureAuth() {
        val aliceX = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
        val bobX = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
        val aliceEphem = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
        val bobEphem = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
        val bobKem = com.example.core.crypto.HybridPostQuantumCrypto.generateMlKem768KeyPair()
        val aliceEd = com.example.core.crypto.HybridPostQuantumCrypto.generateEd25519KeyPair()

        // Encapsulate / decapsulate ML-KEM-768
        val encap = com.example.core.crypto.HybridPostQuantumCrypto.mlKem768Encapsulate(bobKem.publicKey)
        val decapSecret = com.example.core.crypto.HybridPostQuantumCrypto.mlKem768Decapsulate(bobKem.privateKey, encap.ciphertext)
        assertArrayEquals(encap.sharedSecret, decapSecret)

        // X25519 static & ephemeral agreement
        val xIdAlice = com.example.core.crypto.HybridPostQuantumCrypto.computeX25519SharedSecret(aliceX.privateKey, bobX.publicKey)
        val xIdBob = com.example.core.crypto.HybridPostQuantumCrypto.computeX25519SharedSecret(bobX.privateKey, aliceX.publicKey)
        assertArrayEquals(xIdAlice, xIdBob)

        val xEpAlice = com.example.core.crypto.HybridPostQuantumCrypto.computeX25519SharedSecret(aliceEphem.privateKey, bobEphem.publicKey)
        val xEpBob = com.example.core.crypto.HybridPostQuantumCrypto.computeX25519SharedSecret(bobEphem.privateKey, aliceEphem.publicKey)
        assertArrayEquals(xEpAlice, xEpBob)

        // Hybrid 2048-bit root key derivation matches on both peers
        val transcript = "baynana-test-transcript".toByteArray(Charsets.UTF_8)
        val aliceRoot = com.example.core.crypto.HybridPostQuantumCrypto.deriveHybridRootKey2048(
            ecdhP384Secret = ByteArray(48) { 0x42 },
            x25519IdentitySecret = xIdAlice,
            x25519EphemeralSecret = xEpAlice,
            mlKem768Secret = encap.sharedSecret,
            transcriptInfo = transcript
        )
        val bobRoot = com.example.core.crypto.HybridPostQuantumCrypto.deriveHybridRootKey2048(
            ecdhP384Secret = ByteArray(48) { 0x42 },
            x25519IdentitySecret = xIdBob,
            x25519EphemeralSecret = xEpBob,
            mlKem768Secret = decapSecret,
            transcriptInfo = transcript
        )
        assertEquals(256, aliceRoot.size)
        assertArrayEquals(aliceRoot, bobRoot)

        // Ed25519 signing & tamper rejection
        val sig = com.example.core.crypto.HybridPostQuantumCrypto.ed25519Sign(aliceEd.privateKey, transcript)
        assertTrue(com.example.core.crypto.HybridPostQuantumCrypto.ed25519Verify(aliceEd.publicKey, transcript, sig))
        val badTranscript = "baynana-test-tampered!".toByteArray(Charsets.UTF_8)
        assertTrue(!com.example.core.crypto.HybridPostQuantumCrypto.ed25519Verify(aliceEd.publicKey, badTranscript, sig))

        // Low-order all-zero X25519 key must be rejected
        val rejectedZero = runCatching {
            com.example.core.crypto.HybridPostQuantumCrypto.computeX25519SharedSecret(aliceX.privateKey, ByteArray(32))
        }.isFailure
        assertTrue("All-zero X25519 public key must be rejected", rejectedZero)
    }

    @Test
    fun doubleRatchet_supportsMultiTurnOutOfOrderReplayDefenseAndRollback() {
        val root = ByteArray(256) { (it * 19 + 5).toByte() }
        val aliceDh = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()
        val bobDh = com.example.core.crypto.HybridPostQuantumCrypto.generateX25519KeyPair()

        val alice = com.example.core.crypto.DoubleRatchetEngine.initialize(
            sharedHybridRoot2048 = root,
            myInitialDhPair = aliceDh,
            peerInitialDhPub = bobDh.publicKey,
            isInitiator = true,
            sessionEpoch = 77L
        )
        val bob = com.example.core.crypto.DoubleRatchetEngine.initialize(
            sharedHybridRoot2048 = root,
            myInitialDhPair = bobDh,
            peerInitialDhPub = aliceDh.publicKey,
            isInitiator = false,
            sessionEpoch = 77L
        )

        // Alice sends 2 messages; deliver out-of-order (m1 before m0)
        val m0 = alice.encrypt("رسالة 0".toByteArray(Charsets.UTF_8), "alice")
        val m1 = alice.encrypt("رسالة 1".toByteArray(Charsets.UTF_8), "alice")
        assertNotEquals(m0.ciphertextBase64, m1.ciphertextBase64)

        val d1 = String(bob.decrypt(m1.header, m1.ciphertextBase64, "alice"), Charsets.UTF_8)
        val d0 = String(bob.decrypt(m0.header, m0.ciphertextBase64, "alice"), Charsets.UTF_8)
        assertEquals("رسالة 1", d1)
        assertEquals("رسالة 0", d0)

        // Replay of m0 must throw SecurityException
        val replayRejected = runCatching {
            bob.decrypt(m0.header, m0.ciphertextBase64, "alice")
        }.exceptionOrNull() is SecurityException
        assertTrue("Replayed ratchet packet must be rejected", replayRejected)

        // Spoofed/tampered packet must fail without corrupting Bob->Alice turn
        val m2 = alice.encrypt("رسالة 2".toByteArray(Charsets.UTF_8), "alice")
        val spoofRejected = runCatching {
            bob.decrypt(m2.header.copy(msgNumber = 9), m2.ciphertextBase64, "alice")
        }.isFailure
        assertTrue("Tampered ratchet header must fail", spoofRejected)
        assertEquals("رسالة 2", String(bob.decrypt(m2.header, m2.ciphertextBase64, "alice"), Charsets.UTF_8))

        // Bob replies -> Alice decrypts seamlessly
        val r0 = bob.encrypt("رد بوب 0".toByteArray(Charsets.UTF_8), "bob")
        assertEquals("رد بوب 0", String(alice.decrypt(r0.header, r0.ciphertextBase64, "bob"), Charsets.UTF_8))
    }
}

