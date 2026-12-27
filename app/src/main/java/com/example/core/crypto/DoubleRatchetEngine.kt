package com.example.core.crypto

import android.util.Base64
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Double Ratchet Engine providing per-message Forward Secrecy and Post-Compromise
 * Self-Healing over Paranoia C4-2048 (C4V3) with dynamic AAD header binding and
 * strict replay protection.
 *
 * Compatible with Android API 24..36+ and JVM unit tests.
 */
class DoubleRatchetEngine private constructor(
    private var rootKey: ByteArray,
    private var myDhKeyPair: HybridPostQuantumCrypto.RawKeyPair,
    private var peerDhPub: ByteArray?,
    private var sendChainKey: ByteArray?,
    private var recvChainKey: ByteArray?,
    private var sendMsgNum: Int = 0,
    private var recvMsgNum: Int = 0,
    private var prevSendChainLen: Int = 0,
    val sessionEpoch: Long,
    private val random: SecureRandom = SecureRandom()
) {
    data class RatchetHeader(
        val dhPublicKeyBase64: String,
        val msgNumber: Int,
        val prevChainLen: Int,
        val epoch: Long
    )

    data class EncryptedRatchetMessage(
        val header: RatchetHeader,
        val ciphertextBase64: String
    )

    private data class SkippedKeyId(val dhPubBase64: String, val msgNum: Int)

    private val lock = Any()
    private val skippedKeys = LinkedHashMap<SkippedKeyId, ByteArray>()
    private val consumedKeys = LinkedHashSet<SkippedKeyId>()

    fun encrypt(
        plaintext: ByteArray,
        senderDeviceId: String
    ): EncryptedRatchetMessage = synchronized(lock) {
        val currentSendChain = sendChainKey
            ?: throw IllegalStateException("Send chain not initialized")
        val (nextChainKey, messageKey2048) = kdfChainStep(currentSendChain)
        ParanoiaC4Cipher.zeroize(currentSendChain)
        sendChainKey = nextChainKey

        val header = RatchetHeader(
            dhPublicKeyBase64 = encodeB64(myDhKeyPair.publicKey),
            msgNumber = sendMsgNum,
            prevChainLen = prevSendChainLen,
            epoch = sessionEpoch
        )
        sendMsgNum++

        val aad = buildAad(senderDeviceId, header)
        return try {
            val ct = ParanoiaC4Cipher.encryptC42048V3(plaintext, messageKey2048, aad, random)
            EncryptedRatchetMessage(
                header = header,
                ciphertextBase64 = encodeB64(ct)
            )
        } finally {
            ParanoiaC4Cipher.zeroize(messageKey2048)
        }
    }

    fun decrypt(
        header: RatchetHeader,
        ciphertextBase64: String,
        senderDeviceId: String
    ): ByteArray = synchronized(lock) {
        require(header.epoch == sessionEpoch) { "Ratchet epoch mismatch" }
        require(header.msgNumber >= 0 && header.prevChainLen >= 0) { "Invalid ratchet counter" }

        val keyId = SkippedKeyId(header.dhPublicKeyBase64, header.msgNumber)
        if (consumedKeys.contains(keyId)) {
            throw SecurityException("Replay packet rejected: epoch=${header.epoch}, n=${header.msgNumber}")
        }

        val aad = buildAad(senderDeviceId, header)
        val ciphertext = decodeB64(ciphertextBase64)

        // 1. Check skipped out-of-order message keys first
        val skippedMk = skippedKeys.remove(keyId)
        if (skippedMk != null) {
            return try {
                val plain = ParanoiaC4Cipher.decryptC42048V3(ciphertext, skippedMk, aad)
                recordConsumed(keyId)
                plain
            } finally {
                ParanoiaC4Cipher.zeroize(skippedMk)
            }
        }

        // 2. If peer rotated their ephemeral X25519 ratchet key, advance DH ratchet
        val headerDhBytes = decodeB64(header.dhPublicKeyBase64)
        require(headerDhBytes.size == 32) { "Invalid ratchet DH public key" }

        val currentPeerDh = peerDhPub
        val needsDhRatchet = currentPeerDh == null || !currentPeerDh.contentEquals(headerDhBytes)
        if (needsDhRatchet) {
            // Save snapshot of old state in case authentication fails (never corrupt live ratchet on spoofed packet)
            val savedRoot = rootKey.copyOf()
            val savedMyDh = HybridPostQuantumCrypto.RawKeyPair(myDhKeyPair.publicKey.copyOf(), myDhKeyPair.privateKey.copyOf())
            val savedPeerDh = peerDhPub?.copyOf()
            val savedSendCk = sendChainKey?.copyOf()
            val savedRecvCk = recvChainKey?.copyOf()
            val savedSendN = sendMsgNum
            val savedRecvN = recvMsgNum
            val savedPrevLen = prevSendChainLen

            try {
                // Skip remaining keys from old receive chain (if any)
                val tempSkipped = mutableListOf<Pair<SkippedKeyId, ByteArray>>()
                if (savedPeerDh != null && savedRecvCk != null) {
                    val peerB64 = encodeB64(savedPeerDh)
                    val skipCount = header.prevChainLen - recvMsgNum
                    if (skipCount in 1..MAX_SKIPPED_PER_STEP) {
                        var ck = savedRecvCk.copyOf()
                        for (n in recvMsgNum until header.prevChainLen) {
                            val (nextCk, mk) = kdfChainStep(ck)
                            ParanoiaC4Cipher.zeroize(ck)
                            ck = nextCk
                            tempSkipped.add(SkippedKeyId(peerB64, n) to mk)
                        }
                        ParanoiaC4Cipher.zeroize(ck)
                    }
                }

                // DH Ratchet Step 1: derive receiving chain with new peer DH pub
                val dhRecv = HybridPostQuantumCrypto.computeX25519SharedSecret(myDhKeyPair.privateKey, headerDhBytes)
                val (rootAfterRecv, newRecvChain) = kdfRootStep(rootKey, dhRecv)
                ParanoiaC4Cipher.zeroize(dhRecv)

                // Derive candidate message key at header.msgNumber on the new receiving chain
                val (candidateMk, nextRecvChain, extraSkipped) = advanceChainTo(
                    header.dhPublicKeyBase64,
                    newRecvChain,
                    startIndex = 0,
                    targetIndex = header.msgNumber
                )
                ParanoiaC4Cipher.zeroize(newRecvChain)

                // Authenticate & decrypt FIRST before committing ratchet state!
                val plain = try {
                    ParanoiaC4Cipher.decryptC42048V3(ciphertext, candidateMk, aad)
                } finally {
                    ParanoiaC4Cipher.zeroize(candidateMk)
                }

                // Auth succeeded -> commit DH Ratchet Step 2 (generate fresh ephemeral X25519 for sending = self-healing)
                val newMyDh = HybridPostQuantumCrypto.generateX25519KeyPair(random)
                val dhSend = HybridPostQuantumCrypto.computeX25519SharedSecret(newMyDh.privateKey, headerDhBytes)
                val (finalRoot, newSendChain) = kdfRootStep(rootAfterRecv, dhSend)
                ParanoiaC4Cipher.zeroize(dhSend, rootAfterRecv)

                // Commit state and wipe old secret material
                ParanoiaC4Cipher.zeroize(rootKey, myDhKeyPair.privateKey, sendChainKey, recvChainKey)
                rootKey = finalRoot
                myDhKeyPair = newMyDh
                peerDhPub = headerDhBytes
                prevSendChainLen = savedSendN
                sendMsgNum = 0
                sendChainKey = newSendChain
                recvChainKey = nextRecvChain
                recvMsgNum = header.msgNumber + 1

                for ((id, mk) in tempSkipped) storeSkipped(id, mk)
                for ((id, mk) in extraSkipped) storeSkipped(id, mk)
                recordConsumed(keyId)
                ParanoiaC4Cipher.zeroize(savedRoot, savedMyDh.privateKey, savedSendCk, savedRecvCk)
                return plain
            } catch (e: Exception) {
                // Roll back cleanly so tampered/spoofed packets cannot DoS the session
                ParanoiaC4Cipher.zeroize(rootKey, myDhKeyPair.privateKey, sendChainKey, recvChainKey)
                rootKey = savedRoot
                myDhKeyPair = savedMyDh
                peerDhPub = savedPeerDh
                sendChainKey = savedSendCk
                recvChainKey = savedRecvCk
                sendMsgNum = savedSendN
                recvMsgNum = savedRecvN
                prevSendChainLen = savedPrevLen
                throw e
            }
        }

        // 3. Same peer DH pub: advance symmetric receiving chain
        val currentRecvCk = recvChainKey ?: throw IllegalStateException("Receive chain not initialized")
        if (header.msgNumber < recvMsgNum) {
            throw SecurityException("Replay or already-passed message rejected: n=${header.msgNumber} < $recvMsgNum")
        }
        val (candidateMk, nextRecvChain, extraSkipped) = advanceChainTo(
            header.dhPublicKeyBase64,
            currentRecvCk,
            startIndex = recvMsgNum,
            targetIndex = header.msgNumber
        )
        val plain = try {
            ParanoiaC4Cipher.decryptC42048V3(ciphertext, candidateMk, aad)
        } catch (e: Exception) {
            ParanoiaC4Cipher.zeroize(nextRecvChain)
            for ((_, mk) in extraSkipped) ParanoiaC4Cipher.zeroize(mk)
            throw e
        } finally {
            ParanoiaC4Cipher.zeroize(candidateMk)
        }

        // Commit state after successful verification
        ParanoiaC4Cipher.zeroize(currentRecvCk)
        recvChainKey = nextRecvChain
        recvMsgNum = header.msgNumber + 1
        for ((id, mk) in extraSkipped) storeSkipped(id, mk)
        recordConsumed(keyId)
        return plain
    }

    fun destroy() = synchronized(lock) {
        ParanoiaC4Cipher.zeroize(rootKey, myDhKeyPair.privateKey, sendChainKey, recvChainKey)
        for (mk in skippedKeys.values) ParanoiaC4Cipher.zeroize(mk)
        skippedKeys.clear()
        consumedKeys.clear()
    }

    private fun advanceChainTo(
        dhPubB64: String,
        chainKeyStart: ByteArray,
        startIndex: Int,
        targetIndex: Int
    ): Triple<ByteArray, ByteArray, List<Pair<SkippedKeyId, ByteArray>>> {
        val gap = targetIndex - startIndex
        require(gap in 0..MAX_SKIPPED_PER_STEP) { "Skipped message gap too large: $gap" }
        var ck = chainKeyStart.copyOf()
        val skipped = mutableListOf<Pair<SkippedKeyId, ByteArray>>()
        for (n in startIndex until targetIndex) {
            val (nextCk, mk) = kdfChainStep(ck)
            ParanoiaC4Cipher.zeroize(ck)
            ck = nextCk
            skipped.add(SkippedKeyId(dhPubB64, n) to mk)
        }
        val (finalCk, targetMk) = kdfChainStep(ck)
        ParanoiaC4Cipher.zeroize(ck)
        return Triple(targetMk, finalCk, skipped)
    }

    private fun storeSkipped(id: SkippedKeyId, key: ByteArray) {
        if (consumedKeys.contains(id)) {
            ParanoiaC4Cipher.zeroize(key)
            return
        }
        skippedKeys[id] = key
        while (skippedKeys.size > MAX_SKIPPED_KEYS) {
            val it = skippedKeys.entries.iterator()
            if (it.hasNext()) {
                val oldest = it.next()
                ParanoiaC4Cipher.zeroize(oldest.value)
                it.remove()
            }
        }
    }

    private fun recordConsumed(id: SkippedKeyId) {
        consumedKeys.add(id)
        while (consumedKeys.size > MAX_CONSUMED_HISTORY) {
            val it = consumedKeys.iterator()
            if (it.hasNext()) {
                it.next()
                it.remove()
            }
        }
    }

    companion object {
        private const val MAX_SKIPPED_PER_STEP = 64
        private const val MAX_SKIPPED_KEYS = 160
        private const val MAX_CONSUMED_HISTORY = 1024
        private val ROOT_KDF_INFO = "Baynana-DR-Root-v3".toByteArray(Charsets.UTF_8)
        private val CHAIN_STEP_MSG = byteArrayOf(0x01)
        private val CHAIN_STEP_NEXT = byteArrayOf(0x02)

        /**
         * Initializes a symmetric pair of Double Ratchet sessions from the shared hybrid PQ
         * 2048-bit root key and both peers' initial ephemeral X25519 ratchet keys.
         */
        fun initialize(
            sharedHybridRoot2048: ByteArray,
            myInitialDhPair: HybridPostQuantumCrypto.RawKeyPair,
            peerInitialDhPub: ByteArray,
            isInitiator: Boolean,
            sessionEpoch: Long = 1L,
            random: SecureRandom = SecureRandom()
        ): DoubleRatchetEngine {
            require(sharedHybridRoot2048.size >= ParanoiaC4Cipher.MASTER_KEY_BYTES) { "Root key too short" }
            require(peerInitialDhPub.size == 32) { "Invalid peer initial X25519 key" }

            // Derive initial bidirectional chain keys from root so both peers can immediately transmit
            val initExpanded = ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = sharedHybridRoot2048,
                salt = "Baynana-DR-Init-Chains-v3".toByteArray(Charsets.UTF_8),
                info = ByteBuffer.allocate(8).putLong(sessionEpoch).array(),
                length = 96
            )
            val rootCopy = initExpanded.copyOfRange(0, 32)
            val chainA = initExpanded.copyOfRange(32, 64)
            val chainB = initExpanded.copyOfRange(64, 96)
            ParanoiaC4Cipher.zeroize(initExpanded)

            return DoubleRatchetEngine(
                rootKey = rootCopy,
                myDhKeyPair = HybridPostQuantumCrypto.RawKeyPair(
                    myInitialDhPair.publicKey.copyOf(),
                    myInitialDhPair.privateKey.copyOf()
                ),
                peerDhPub = peerInitialDhPub.copyOf(),
                sendChainKey = if (isInitiator) chainA else chainB,
                recvChainKey = if (isInitiator) chainB else chainA,
                sessionEpoch = sessionEpoch,
                random = random
            )
        }

        private fun kdfRootStep(rootKey: ByteArray, dhOutput: ByteArray): Pair<ByteArray, ByteArray> {
            val out = ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = dhOutput,
                salt = rootKey,
                info = ROOT_KDF_INFO,
                length = 64
            )
            val newRoot = out.copyOfRange(0, 32)
            val newChain = out.copyOfRange(32, 64)
            ParanoiaC4Cipher.zeroize(out)
            return newRoot to newChain
        }

        private fun kdfChainStep(chainKey: ByteArray): Pair<ByteArray, ByteArray> {
            val nextMac = Mac.getInstance("HmacSHA512")
            nextMac.init(SecretKeySpec(chainKey, "HmacSHA512"))
            val nextChainRaw = nextMac.doFinal(CHAIN_STEP_NEXT)
            val nextChain = nextChainRaw.copyOfRange(0, 32)

            val msgMac = Mac.getInstance("HmacSHA512")
            msgMac.init(SecretKeySpec(chainKey, "HmacSHA512"))
            val msgSeed = msgMac.doFinal(CHAIN_STEP_MSG)

            val msgKey2048 = ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = msgSeed,
                salt = chainKey,
                info = "Baynana-DR-MsgKey-C4-2048".toByteArray(Charsets.UTF_8),
                length = ParanoiaC4Cipher.MASTER_KEY_BYTES
            )
            ParanoiaC4Cipher.zeroize(nextChainRaw, msgSeed)
            return nextChain to msgKey2048
        }

        private fun buildAad(senderDeviceId: String, header: RatchetHeader): ByteArray {
            return "C4V3|DR|$senderDeviceId|${header.epoch}|${header.msgNumber}|${header.prevChainLen}|${header.dhPublicKeyBase64}"
                .toByteArray(Charsets.UTF_8)
        }

        private fun encodeB64(bytes: ByteArray): String =
            runCatching { Base64.encodeToString(bytes, Base64.NO_WRAP) }
                .getOrElse { java.util.Base64.getEncoder().encodeToString(bytes) }

        private fun decodeB64(text: String): ByteArray =
            runCatching { Base64.decode(text, Base64.NO_WRAP) }
                .getOrElse { java.util.Base64.getDecoder().decode(text) }
    }
}
