package com.example.core.crypto

import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.generators.Ed25519KeyPairGenerator
import org.bouncycastle.crypto.generators.X25519KeyPairGenerator
import org.bouncycastle.crypto.params.Ed25519KeyGenerationParameters
import org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.params.X25519KeyGenerationParameters
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMExtractor
import org.bouncycastle.pqc.crypto.mlkem.MLKEMGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyGenerationParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMKeyPairGenerator
import org.bouncycastle.pqc.crypto.mlkem.MLKEMParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPrivateKeyParameters
import org.bouncycastle.pqc.crypto.mlkem.MLKEMPublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer
import java.io.ByteArrayOutputStream
import java.security.SecureRandom

/**
 * Post-Quantum Hybrid Key Exchange & Signature Engine (Wasla-grade + Baynana C4-2048).
 *
 * Uses BouncyCastle lightweight API directly to avoid colliding with Android's built-in
 * truncated JCA "BC" provider on API 24..36+.
 *
 * Algorithms:
 * - X25519 (Curve25519 Diffie-Hellman)
 * - ML-KEM-768 (NIST FIPS 203 post-quantum Key Encapsulation Mechanism)
 * - Ed25519 (Edwards-curve digital signatures for handshake authentication)
 */
object HybridPostQuantumCrypto {

    data class RawKeyPair(
        val publicKey: ByteArray,
        val privateKey: ByteArray
    )

    data class KemEncapsulation(
        val sharedSecret: ByteArray,
        val ciphertext: ByteArray
    )

    private val HYBRID_ROOT_SALT = "Baynana-PQ-Hybrid-MLKEM768-X25519-v3".toByteArray(Charsets.UTF_8)

    fun generateX25519KeyPair(random: SecureRandom = SecureRandom()): RawKeyPair {
        val gen = X25519KeyPairGenerator()
        gen.init(X25519KeyGenerationParameters(random))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as X25519PublicKeyParameters).encoded
        val priv = (pair.private as X25519PrivateKeyParameters).encoded
        return RawKeyPair(publicKey = pub, privateKey = priv)
    }

    fun computeX25519SharedSecret(myPrivateKey: ByteArray, peerPublicKey: ByteArray): ByteArray {
        require(myPrivateKey.size == 32) { "Invalid X25519 private key length" }
        require(peerPublicKey.size == 32) { "Invalid X25519 public key length" }
        val agreement = X25519Agreement()
        agreement.init(X25519PrivateKeyParameters(myPrivateKey, 0))
        val secret = ByteArray(agreement.agreementSize)
        agreement.calculateAgreement(X25519PublicKeyParameters(peerPublicKey, 0), secret, 0)
        // Guard against low-order all-zero Curve25519 public key
        require(secret.any { it != 0.toByte() }) { "Rejected low-order X25519 public key" }
        return secret
    }

    fun generateMlKem768KeyPair(random: SecureRandom = SecureRandom()): RawKeyPair {
        val gen = MLKEMKeyPairGenerator()
        gen.init(MLKEMKeyGenerationParameters(random, MLKEMParameters.ml_kem_768))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as MLKEMPublicKeyParameters).encoded
        val priv = (pair.private as MLKEMPrivateKeyParameters).encoded
        return RawKeyPair(publicKey = pub, privateKey = priv)
    }

    fun mlKem768Encapsulate(peerPublicKey: ByteArray, random: SecureRandom = SecureRandom()): KemEncapsulation {
        val pubParams = MLKEMPublicKeyParameters(MLKEMParameters.ml_kem_768, peerPublicKey)
        val generator = MLKEMGenerator(random)
        val secretWithEncap = generator.generateEncapsulated(pubParams)
        return KemEncapsulation(
            sharedSecret = secretWithEncap.secret.copyOf(),
            ciphertext = secretWithEncap.encapsulation.copyOf()
        )
    }

    fun mlKem768Decapsulate(myPrivateKey: ByteArray, ciphertext: ByteArray): ByteArray {
        val privParams = MLKEMPrivateKeyParameters(MLKEMParameters.ml_kem_768, myPrivateKey)
        val extractor = MLKEMExtractor(privParams)
        return extractor.extractSecret(ciphertext)
    }

    fun generateEd25519KeyPair(random: SecureRandom = SecureRandom()): RawKeyPair {
        val gen = Ed25519KeyPairGenerator()
        gen.init(Ed25519KeyGenerationParameters(random))
        val pair = gen.generateKeyPair()
        val pub = (pair.public as Ed25519PublicKeyParameters).encoded
        val priv = (pair.private as Ed25519PrivateKeyParameters).encoded
        return RawKeyPair(publicKey = pub, privateKey = priv)
    }

    fun ed25519Sign(privateKey: ByteArray, message: ByteArray): ByteArray {
        require(privateKey.size == 32) { "Invalid Ed25519 private key length" }
        val signer = Ed25519Signer()
        signer.init(true, Ed25519PrivateKeyParameters(privateKey, 0))
        signer.update(message, 0, message.size)
        return signer.generateSignature()
    }

    fun ed25519Verify(publicKey: ByteArray, message: ByteArray, signature: ByteArray): Boolean {
        if (publicKey.size != 32 || signature.size != 64) return false
        return runCatching {
            val verifier = Ed25519Signer()
            verifier.init(false, Ed25519PublicKeyParameters(publicKey, 0))
            verifier.update(message, 0, message.size)
            verifier.verifySignature(signature)
        }.getOrDefault(false)
    }

    /**
     * Combines classic ECDH P-384, static X25519, ephemeral X25519, and post-quantum ML-KEM-768
     * shared secrets via HKDF-SHA512 into a 2048-bit (256-byte) hybrid root key.
     *
     * Breaking this root key requires breaking ALL included algorithms simultaneously.
     */
    fun deriveHybridRootKey2048(
        ecdhP384Secret: ByteArray?,
        x25519IdentitySecret: ByteArray,
        x25519EphemeralSecret: ByteArray?,
        mlKem768Secret: ByteArray,
        transcriptInfo: ByteArray
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun writeComponent(label: String, bytes: ByteArray?) {
            if (bytes == null || bytes.isEmpty()) return
            val labelBytes = label.toByteArray(Charsets.US_ASCII)
            out.write(labelBytes.size)
            out.write(labelBytes)
            out.write((bytes.size ushr 8) and 0xFF)
            out.write(bytes.size and 0xFF)
            out.write(bytes)
        }
        writeComponent("ECDH384", ecdhP384Secret)
        writeComponent("X25519-ID", x25519IdentitySecret)
        writeComponent("X25519-EP", x25519EphemeralSecret)
        writeComponent("MLKEM768", mlKem768Secret)
        val combinedIkm = out.toByteArray()
        return try {
            ParanoiaC4Cipher.hkdfSha512Expand(
                ikm = combinedIkm,
                salt = HYBRID_ROOT_SALT,
                info = transcriptInfo,
                length = ParanoiaC4Cipher.MASTER_KEY_BYTES
            )
        } finally {
            ParanoiaC4Cipher.zeroize(combinedIkm)
        }
    }
}
