package com.example.data.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

data class PasswordValidationResult(
    val valid: Boolean,
    val message: String
)

object SecurityAuthHelper {

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16
    const val MAX_FAILED_OWNER_ATTEMPTS = 5
    const val OWNER_LOCKOUT_DURATION_MS = 15L * 60L * 1000L
    const val OTP_EXPIRY_MS = 5L * 60L * 1000L
    const val OTP_COOLDOWN_MS = 30L * 1000L

    private val secureRandom = SecureRandom()

    fun validateStrongPassword(password: String): PasswordValidationResult {
        if (password.length < 10) {
            return PasswordValidationResult(false, "Password must be at least 10 characters long.")
        }
        if (!password.any { it.isUpperCase() }) {
            return PasswordValidationResult(false, "Password must contain at least 1 uppercase letter.")
        }
        if (!password.any { it.isLowerCase() }) {
            return PasswordValidationResult(false, "Password must contain at least 1 lowercase letter.")
        }
        if (!password.any { it.isDigit() }) {
            return PasswordValidationResult(false, "Password must contain at least 1 number.")
        }
        if (!password.any { !it.isLetterOrDigit() }) {
            return PasswordValidationResult(false, "Password must contain at least 1 special symbol (e.g. @, #, !).")
        }
        return PasswordValidationResult(true, "Strong password verified.")
    }

    fun hashPassword(password: String, explicitSalt: ByteArray? = null): String {
        val salt = explicitSalt ?: ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_BITS)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val derived = factory.generateSecret(spec).encoded
        spec.clearPassword()
        val encoder = Base64.getEncoder()
        return "pbkdf2$$PBKDF2_ITERATIONS$${encoder.encodeToString(salt)}$${encoder.encodeToString(derived)}"
    }

    fun verifyPassword(password: String, storedHash: String): Boolean {
        if (!storedHash.startsWith("pbkdf2$")) return false
        val parts = storedHash.split("$")
        if (parts.size != 4) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations < 10_000) return false
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(parts[2]) }.getOrNull() ?: return false
        val expectedHash = runCatching { decoder.decode(parts[3]) }.getOrNull() ?: return false

        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, expectedHash.size * 8)
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGORITHM)
        val candidateHash = factory.generateSecret(spec).encoded
        spec.clearPassword()
        return MessageDigest.isEqual(expectedHash, candidateHash)
    }

    fun generateNumericOtp(length: Int = 6): String {
        val digits = length.coerceIn(4, 8)
        return buildString(digits) {
            repeat(digits) {
                append(secureRandom.nextInt(10))
            }
        }
    }

    fun hashOtp(otp: String, explicitSalt: ByteArray? = null): String {
        val salt = explicitSalt ?: ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(otp.trim().toByteArray(Charsets.UTF_8))
        val hash = digest.digest()
        val encoder = Base64.getEncoder()
        return "sha256$${encoder.encodeToString(salt)}$${encoder.encodeToString(hash)}"
    }

    fun verifyOtp(otp: String, storedHash: String): Boolean {
        if (!storedHash.startsWith("sha256$")) return false
        val parts = storedHash.split("$")
        if (parts.size != 3) return false
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(parts[1]) }.getOrNull() ?: return false
        val expected = runCatching { decoder.decode(parts[2]) }.getOrNull() ?: return false
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(otp.trim().toByteArray(Charsets.UTF_8))
        val actual = digest.digest()
        return MessageDigest.isEqual(expected, actual)
    }

    fun normalizeMobileDigits(raw: String): String {
        val digits = raw.filter { it.isDigit() }
        return if (digits.length > 10 && digits.startsWith("91") && digits.length == 12) {
            digits.substring(2)
        } else {
            digits
        }
    }

    fun isValidMobileNumber(raw: String): Boolean {
        val digits = normalizeMobileDigits(raw)
        return digits.length in 10..15
    }

    fun generateShopkeeperLoginId(shopName: String): String {
        val prefix = shopName.uppercase()
            .filter { it.isLetterOrDigit() }
            .take(4)
            .ifBlank { "SHOP" }
        val num = 1000 + secureRandom.nextInt(9000)
        return "MM-SK-$prefix-$num"
    }

    fun generateTemporaryPassword(): String {
        val upper = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        val lower = "abcdefghijkmnopqrstuvwxyz"
        val nums = "23456789"
        val symbols = "@#$%&*"
        val chars = buildList {
            repeat(3) { add(upper[secureRandom.nextInt(upper.length)]) }
            repeat(4) { add(lower[secureRandom.nextInt(lower.length)]) }
            repeat(3) { add(nums[secureRandom.nextInt(nums.length)]) }
            repeat(2) { add(symbols[secureRandom.nextInt(symbols.length)]) }
        }.shuffled(secureRandom)
        return chars.joinToString("")
    }
}
