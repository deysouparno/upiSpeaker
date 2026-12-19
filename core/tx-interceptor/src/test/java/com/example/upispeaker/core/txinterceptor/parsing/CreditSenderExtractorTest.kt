package com.example.upispeaker.core.txinterceptor.parsing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CreditSenderExtractorTest {

    @Test
    fun googlePay_paidYou() {
        assertEquals(
            "Rahul Sharma",
            CreditSenderExtractor.extract("Rahul Sharma paid you ₹500 on Google Pay")
        )
    }

    @Test
    fun googlePay_receivedFrom() {
        assertEquals(
            "Priya Verma",
            CreditSenderExtractor.extract("Received ₹1,250.00 from Priya Verma via UPI")
        )
    }

    @Test
    fun phonePe_moneyReceived() {
        assertEquals(
            "Amit Kumar",
            CreditSenderExtractor.extract("Money received from Amit Kumar on PhonePe")
        )
    }

    @Test
    fun paytm_receivedRsFrom() {
        assertEquals(
            "Sneha Gupta",
            CreditSenderExtractor.extract("Received Rs.300 from Sneha Gupta")
        )
    }

    @Test
    fun cred_youReceived() {
        assertEquals(
            "Vikram Rao",
            CreditSenderExtractor.extract("You received ₹2000 from Vikram Rao in your bank")
        )
    }

    @Test
    fun phoneNumberFallback() {
        assertEquals(
            "+91 98765 43210",
            CreditSenderExtractor.extract("Received ₹100 from 9876543210 on UPI")
        )
    }

    @Test
    fun phoneNumberWithCountryCode() {
        assertEquals(
            "+91 91234 56789",
            CreditSenderExtractor.extract("₹50 paid you by +91 91234 56789")
        )
    }

    @Test
    fun noSender_returnsNull() {
        assertNull(CreditSenderExtractor.extract("You have received ₹500 in your account"))
    }

    @Test
    fun emptyMessage_returnsNull() {
        assertNull(CreditSenderExtractor.extract(""))
    }
}
