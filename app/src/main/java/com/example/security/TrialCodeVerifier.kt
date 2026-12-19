package com.example.security

import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Vérification du code de validation par PBKDF2WithHmacSHA1 (120 000 itérations, clé 256 bits)
 * et comparaison en temps constant. Aucun code en clair n'est stocké dans l'application.
 */
object TrialCodeVerifier {
    private const val ALGORITHM = "PBKDF2WithHmacSHA1"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256

    private const val EXPECTED_SALT_HEX = "da72fc76f7a3ecdab16a12de26c943c4"
    private const val EXPECTED_HASH_HEX = "9c38b20133fdda56319998b9e1edabf3e0ad19a03044c3cdbd08cfc410e21ba5"

    private val expectedSalt: ByteArray by lazy { hexToBytes(EXPECTED_SALT_HEX) }
    private val expectedHash: ByteArray by lazy { hexToBytes(EXPECTED_HASH_HEX) }

    fun verify(inputCode: String): Boolean {
        val cleaned = inputCode.trim()
        if (cleaned.isEmpty() || cleaned.any { !it.isDigit() }) {
            return false
        }
        val derived = deriveKey(
            chars = cleaned.toCharArray(),
            salt = expectedSalt,
            iterations = ITERATIONS,
            keyLengthBits = KEY_LENGTH_BITS
        )
        return try {
            MessageDigest.isEqual(derived, expectedHash)
        } finally {
            derived.fill(0)
        }
    }

    internal fun deriveKey(
        chars: CharArray,
        salt: ByteArray,
        iterations: Int = ITERATIONS,
        keyLengthBits: Int = KEY_LENGTH_BITS
    ): ByteArray {
        val spec = PBEKeySpec(chars, salt, iterations, keyLengthBits)
        return try {
            val factory = SecretKeyFactory.getInstance(ALGORITHM)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
        }
    }

    internal fun hexToBytes(hex: String): ByteArray {
        require(hex.length % 2 == 0) { "Hex length must be even" }
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            val hi = hex[i * 2].digitToInt(16)
            val lo = hex[i * 2 + 1].digitToInt(16)
            result[i] = ((hi shl 4) or lo).toByte()
        }
        return result
    }
}
