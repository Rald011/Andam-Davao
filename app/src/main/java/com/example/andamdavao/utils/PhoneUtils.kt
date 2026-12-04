package com.example.andamdavao.utils

/**
 * Keeps a leading "+" and the digits so every dial site uses the same number.
 * Spaces, dashes and parentheses are dropped.
 */
fun normalizePhone(phone: String): String {
    val trimmed = phone.trim()
    val digits = trimmed.filter { it.isDigit() }
    if (digits.isEmpty()) return ""
    return if (trimmed.startsWith("+")) "+$digits" else digits
}
