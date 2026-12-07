package com.offlinesmstracking.sos

import com.offlinesmstracking.sos.domain.ContactValidationResult
import com.offlinesmstracking.sos.domain.ContactValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ContactValidatorTest {

    @Test
    fun acceptsInternationalNumberWithSpacesAndDashes() {
        val result = ContactValidator.validate("  +63 917-123-4567  ")
        assertTrue(result is ContactValidationResult.Valid)
        assertEquals("+63 917-123-4567", (result as ContactValidationResult.Valid).normalizedNumber)
    }

    @Test
    fun acceptsParenthesizedAndLocalNumbers() {
        val us = ContactValidator.validate("(555) 123-4567")
        val local = ContactValidator.validate("09171234567")
        assertTrue(us is ContactValidationResult.Valid)
        assertTrue(local is ContactValidationResult.Valid)
    }

    @Test
    fun rejectsEmptyWhitespaceSymbolsAndLetters() {
        listOf("", "   ", "---", "abc", "+() -").forEach { raw ->
            val result = ContactValidator.validate(raw)
            assertTrue("Expected invalid for '$raw'", result is ContactValidationResult.Invalid)
        }
    }
}
