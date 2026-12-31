package com.example.sharedrop.core

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cryptographic primitives for authenticated offline peer-to-peer sessions:
 * - Ephemeral ECDH (secp256r1 / P-256) key exchange for per-session forward secrecy
 * - HKDF-style SHA-256 derivation into an AES-256-GCM session key
 * - Constant-time token verification & 6-digit SAS code derivation
 * - Short-lived CSPRNG pairing tokens
 */
object SecurityUtils {

    private const val AES_KEY_BYTES = 32
    private const val GCM_IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private val secureRandom = SecureRandom()

    fun generateSessionId(): String = randomHex(12)

    fun generatePairingToken(): String {
        val bytes = ByteArray(18)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun generateDeviceId(): String = randomHex(16)

    fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        secureRandom.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateEphemeralKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    /**
     * Derives an independent per-session AES-256 key from ephemeral ECDH shared secret
     * bound to the one-time pairing token so MITM or token-less peers cannot join.
     */
    fun deriveSessionKey(
        ownPrivateKey: java.security.PrivateKey,
        peerPublicKeyEncoded: ByteArray,
        pairingToken: String
    ): SecretKey {
        val keyFactory = java.security.KeyFactory.getInstance("EC")
        val peerPublic = keyFactory.generatePublic(
            java.security.spec.X509EncodedKeySpec(peerPublicKeyEncoded)
        )
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(ownPrivateKey)
        agreement.doPhase(peerPublic, true)
        val sharedSecret = agreement.generateSecret()

        val mac = Mac.getInstance("HmacSHA256")
        val salt = MessageDigest.getInstance("SHA-256").digest(pairingToken.toByteArray(Charsets.UTF_8))
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val derived = mac.doFinal(sharedSecret)
        return SecretKeySpec(derived.copyOf(AES_KEY_BYTES), "AES")
    }

    /**
     * Computes a human-verifiable 6-digit Short Authentication String (SAS)
     * from the session key so sender & receiver can visually confirm pairing.
     */
    fun deriveSasCode(sessionKey: SecretKey): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(sessionKey.encoded)
        val num = ((digest[0].toInt() and 0x7F) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        return (num % 1_000_000).toString().padStart(6, '0')
    }

    fun encryptAesGcm(key: SecretKey, plaintext: ByteArray): ByteArray {
        val iv = ByteArray(GCM_IV_BYTES)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(plaintext)
        return iv + ciphertext
    }

    fun decryptAesGcm(key: SecretKey, ivAndCiphertext: ByteArray): ByteArray {
        require(ivAndCiphertext.size >= GCM_IV_BYTES + 16) { "Encrypted frame too short" }
        val iv = ivAndCiphertext.copyOfRange(0, GCM_IV_BYTES)
        val ciphertext = ivAndCiphertext.copyOfRange(GCM_IV_BYTES, ivAndCiphertext.size)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(ciphertext)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    fun computeFingerprint(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.take(8).joinToString(":") { "%02X".format(it) }
    }
}
