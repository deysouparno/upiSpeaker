package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionTextHintsTest {

    @Test
    fun slashUpiDebit_extractsRecipientName() {
        assertEquals(
            "Pranav Pr",
            TransactionTextHints.extractName(
                "Sent Rs.650 from HDFC Bank UPI/DR/D619650915942/PRANAV PR/HDFC/123456",
                TransactionDirection.DEBIT
            )
        )
    }

    @Test
    fun slashUpiP2A_extractsName() {
        assertEquals(
            "Swiggy",
            TransactionTextHints.extractName(
                "UPI/P2A/123456789012/SWIGGY",
                TransactionDirection.DEBIT
            )
        )
    }

    @Test
    fun singleLetter_isNeverAccepted() {
        assertNull(TransactionTextHints.normalizeName("S"))
        assertNull(
            TransactionTextHints.extractName("UPI/DR/123456789012/S", TransactionDirection.DEBIT)
        )
    }

    @Test
    fun normalizeName_titleCases() {
        assertEquals("Pranav Pr", TransactionTextHints.normalizeName("PRANAV PR"))
        assertEquals("Netflix", TransactionTextHints.normalizeName("  NETFLIX "))
    }

    @Test
    fun credit_fallsBackToSenderExtractor() {
        assertEquals(
            "Rahul Sharma",
            TransactionTextHints.extractName(
                "Rahul Sharma paid you ₹500 on Google Pay",
                TransactionDirection.CREDIT
            )
        )
    }
}
