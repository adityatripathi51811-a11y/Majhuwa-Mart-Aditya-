package com.example

import com.example.data.security.SecurityAuthHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAuthHelperTest {

    @Test
    fun `password policy enforces length uppercase lowercase digit and symbol`() {
        assertFalse(SecurityAuthHelper.validateStrongPassword("Short1!").valid)
        assertFalse(SecurityAuthHelper.validateStrongPassword("alllowercase1!").valid)
        assertFalse(SecurityAuthHelper.validateStrongPassword("ALLUPPERCASE1!").valid)
        assertFalse(SecurityAuthHelper.validateStrongPassword("NoDigitsHere!!").valid)
        assertFalse(SecurityAuthHelper.validateStrongPassword("NoSpecialChar123").valid)
        assertTrue(SecurityAuthHelper.validateStrongPassword("MajhuwaOwner@2026").valid)
    }

    @Test
    fun `pbkdf2 password hashing produces salted hashes and verifies accurately`() {
        val secret = "MajhuwaOwner@2026"
        val hash1 = SecurityAuthHelper.hashPassword(secret)
        val hash2 = SecurityAuthHelper.hashPassword(secret)

        assertTrue(hash1.startsWith("pbkdf2$"))
        assertNotEquals(hash1, hash2)
        assertTrue(SecurityAuthHelper.verifyPassword(secret, hash1))
        assertTrue(SecurityAuthHelper.verifyPassword(secret, hash2))
        assertFalse(SecurityAuthHelper.verifyPassword("WrongPass@2026", hash1))
        assertFalse(SecurityAuthHelper.verifyPassword(secret, "plaintext_password"))
    }

    @Test
    fun `otp hashing never exposes plaintext and verifies only matching challenge code`() {
        val code = SecurityAuthHelper.generateNumericOtp(6)
        assertEquals(6, code.length)
        assertTrue(code.all { it.isDigit() })

        val hashed = SecurityAuthHelper.hashOtp(code)
        assertTrue(hashed.startsWith("sha256$"))
        assertFalse(hashed.contains(code))
        assertTrue(SecurityAuthHelper.verifyOtp(code, hashed))
        assertFalse(SecurityAuthHelper.verifyOtp("000000", hashed))
    }

    @Test
    fun `generated temporary passwords always satisfy strong password rules`() {
        repeat(5) {
            val temp = SecurityAuthHelper.generateTemporaryPassword()
            assertTrue("Generated temp password failed policy: $temp", SecurityAuthHelper.validateStrongPassword(temp).valid)
        }
    }

    @Test
    fun `mobile normalization handles Indian 91 prefix and validates bounds`() {
        assertEquals("9876543210", SecurityAuthHelper.normalizeMobileDigits("+91 98765-43210"))
        assertEquals("9876543210", SecurityAuthHelper.normalizeMobileDigits("9876543210"))
        assertTrue(SecurityAuthHelper.isValidMobileNumber("9876543210"))
        assertFalse(SecurityAuthHelper.isValidMobileNumber("12345"))
    }
}
