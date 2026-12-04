package com.example.andamdavao.utils

import com.example.andamdavao.data.model.EmergencyContact

object EmergencyContactValidator {

    const val MAX_NAME_LENGTH = 60
    const val MAX_PHONE_LENGTH = 20
    const val MIN_PHONE_LENGTH = 3
    const val MAX_RELATIONSHIP_LENGTH = 40
    const val MAX_NOTES_LENGTH = 200

    private val PHONE_ALLOWED = Regex("^[0-9+\\-() ]+$")

    fun validationError(contact: EmergencyContact): String? {
        val name = contact.name.trim()
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH) {
            return "Name must be 1 to $MAX_NAME_LENGTH characters."
        }

        val phone = contact.phone.trim()
        if (phone.length !in MIN_PHONE_LENGTH..MAX_PHONE_LENGTH ||
            !PHONE_ALLOWED.matches(phone) ||
            phone.none { it.isDigit() }
        ) {
            return "Phone must be $MIN_PHONE_LENGTH to $MAX_PHONE_LENGTH characters using digits, +, -, spaces, or parentheses."
        }

        val relationship = contact.relationship.trim()
        if (relationship.length > MAX_RELATIONSHIP_LENGTH) {
            return "Relationship must be $MAX_RELATIONSHIP_LENGTH characters or fewer."
        }

        val notes = contact.notes.trim()
        if (notes.length > MAX_NOTES_LENGTH) {
            return "Notes must be $MAX_NOTES_LENGTH characters or fewer."
        }

        return null
    }
}
