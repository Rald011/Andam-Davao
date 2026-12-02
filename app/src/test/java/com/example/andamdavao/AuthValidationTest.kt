package com.example.andamdavao

import com.example.andamdavao.utils.AuthValidation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthValidationTest {

    @Test
    fun validEmail_isAccepted() {
        assertTrue(AuthValidation.isValidEmail("resident@example.com"))
        assertTrue(AuthValidation.isValidEmail("  resident@example.com  "))
    }

    @Test
    fun invalidEmail_isRejected() {
        assertFalse(AuthValidation.isValidEmail(""))
        assertFalse(AuthValidation.isValidEmail("resident"))
        assertFalse(AuthValidation.isValidEmail("resident@example"))
        assertFalse(AuthValidation.isValidEmail("resident @example.com"))
    }

    @Test
    fun passwordNeedsEightCharacters() {
        assertFalse(AuthValidation.isValidPassword("1234567"))
        assertTrue(AuthValidation.isValidPassword("12345678"))
        assertTrue(AuthValidation.isValidPassword("correct horse battery"))
    }

    @Test
    fun passwordChange_rejectsWeakOrMismatchedPasswords() {
        assertNull(AuthValidation.passwordChangeError("12345678", "12345678"))
        assertEquals(
            "Password must be at least 8 characters.",
            AuthValidation.passwordChangeError("1234567", "1234567")
        )
        assertEquals(
            "New passwords do not match.",
            AuthValidation.passwordChangeError("12345678", "12345679")
        )
    }

    @Test
    fun displayName_isTrimmedAndLimited() {
        assertFalse(AuthValidation.isValidDisplayName(""))
        assertFalse(AuthValidation.isValidDisplayName("   "))
        assertTrue(AuthValidation.isValidDisplayName("Maria"))
        assertTrue(AuthValidation.isValidDisplayName("A".repeat(59)))
        assertFalse(AuthValidation.isValidDisplayName("A".repeat(60)))
    }
}
