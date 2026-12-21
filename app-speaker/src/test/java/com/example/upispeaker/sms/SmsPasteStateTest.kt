package com.example.upispeaker.sms

import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsPasteStateTest {

    @Test
    fun constructingAState_doesNotParseAnything() {
        val state = SmsPasteState(input = "Rs 500 debited from a/c XX1234")

        assertFalse(state.parsed)
        assertEquals("", state.amount)
        assertNull(state.direction)
    }

    @Test
    fun parseAutoAdd_prefillsTheEditablePreview() {
        val state = SmsPasteState(input = "Rs 500 debited from a/c XX1234").parse()

        assertTrue(state.parsed)
        assertEquals("500.00", state.amount)
        assertEquals(TransactionDirection.DEBIT, state.direction)
        assertTrue(state.maskedMessage.isNotBlank())
    }

    @Test
    fun parseReview_prefillsSuggestedValues() {
        val state = SmsPasteState(input = "500 debited from a/c XX1234").parse()

        assertTrue(state.parsed)
        assertEquals("500.00", state.amount)
        assertEquals(TransactionDirection.DEBIT, state.direction)
    }

    @Test
    fun parseIgnored_showsWhyAndClearsThePreview() {
        val state = SmsPasteState(input = "123456 is your OTP. Do not share.").parse()

        assertFalse(state.parsed)
        assertEquals("", state.amount)
        assertNull(state.direction)
        assertTrue(state.statusMessage!!.contains("payment"))
    }

    @Test
    fun editAmountAndDirection_thenConfirm() {
        val state = SmsPasteState(input = "Rs 500 debited from a/c XX1234")
            .parse()
            .editAmount("750.5")
            .editDirection(TransactionDirection.CREDIT)
            .editMerchant("Shop")

        val draft = state.confirm()!!

        assertEquals("750.50", draft.amount)
        assertEquals(TransactionDirection.CREDIT, draft.direction)
        assertEquals("Shop", draft.merchantOrVpa)
    }

    @Test
    fun confirm_requiresAValidAmountAndADirection() {
        val parsed = SmsPasteState(input = "500 debited from a/c XX1234").parse()

        assertNull(parsed.copy(direction = null).confirm())
        assertNull(parsed.copy(amount = "0").confirm())
        assertNull(parsed.copy(amount = "1,23,45").confirm())
    }

    @Test
    fun cancel_resetsEverything() {
        val state = SmsPasteState(input = "Rs 500 debited from a/c XX1234")
            .parse()
            .editAmount("900")
            .cancel()

        assertEquals(SmsPasteState(), state)
    }
}
