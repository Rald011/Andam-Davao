package com.example.andamdavao.utils

object AuthValidation {

    const val MIN_PASSWORD_LENGTH = 8
    const val MAX_DISPLAY_NAME_LENGTH = 59

    private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")

    fun isValidEmail(email: String): Boolean {
        val value = email.trim()
        return value.isNotEmpty() && EMAIL_REGEX.matches(value)
    }

    fun isValidPassword(password: String): Boolean = password.length >= MIN_PASSWORD_LENGTH

    fun passwordChangeError(newPassword: String, confirmPassword: String): String? = when {
        !isValidPassword(newPassword) -> "Password must be at least 8 characters."
        newPassword != confirmPassword -> "New passwords do not match."
        else -> null
    }

    fun isValidDisplayName(displayName: String): Boolean {
        val value = displayName.trim()
        return value.isNotEmpty() && value.length <= MAX_DISPLAY_NAME_LENGTH
    }
}
