package com.offlinesmstracking.sos.domain

sealed interface ContactValidationResult {
    data class Valid(val normalizedNumber: String) : ContactValidationResult
    data class Invalid(val reason: String) : ContactValidationResult
}

object ContactValidator {
    private val allowedChars = Regex("""^[0-9+\-\s()]+$""")

    fun validate(rawNumber: String): ContactValidationResult {
        val trimmed = rawNumber.trim()
        if (trimmed.isEmpty()) {
            return ContactValidationResult.Invalid("Enter a primary SOS phone number.")
        }
        if (!allowedChars.matches(trimmed)) {
            return ContactValidationResult.Invalid("Phone number can only include digits, spaces, dashes, parentheses, and +.")
        }
        val digitCount = trimmed.count { it.isDigit() }
        if (digitCount < 3) {
            return ContactValidationResult.Invalid("Enter a valid phone number with dialable digits.")
        }
        return ContactValidationResult.Valid(trimmed)
    }
}
