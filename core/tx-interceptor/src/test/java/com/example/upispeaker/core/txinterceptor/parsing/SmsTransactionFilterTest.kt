package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTransactionFilterTest {

    @Test
    fun hdfcDebitSms_isParsedAndMasked() {
        val sms = "Dear Customer, Rs.1500.00 debited from a/c XX1234 on 29-11-26 to VPA swiggy@ybl " +
            "(UPI Ref No 123456789012). Avl Bal: Rs.10,000.00"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("1500.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("123456789012", parsed.upiRefId)
        assertEquals("swiggy@ybl", parsed.vpa)
        assertFalse(parsed.maskedMessage.contains("XX1234"))
        assertTrue(parsed.maskedMessage.contains("XXXX"))
    }

    @Test
    fun sbiCreditSms_isParsed() {
        val sms = "Dear Customer, Your a/c no. XXXXXXXX1234 is credited by Rs.500.00 on 29Nov26 " +
            "from VPA rahul@oksbi (UPI Ref No 987654321098). SBI"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("500.00", parsed.amount)
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
        assertEquals("987654321098", parsed.upiRefId)
        assertEquals("rahul@oksbi", parsed.vpa)
    }

    @Test
    fun iciciDebitSms_isParsed() {
        val sms = "Dear Customer, Rs.250.00 has been debited from your account XX1234 on 29-Nov-26 " +
            "to VPA merchant@icici. UPI: 111222333444. Avl Bal Rs.5000"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("250.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("111222333444", parsed.upiRefId)
        assertEquals("merchant@icici", parsed.vpa)
    }

    @Test
    fun axisDebitSms_isParsed() {
        val sms = "Rs.1000.00 debited from A/c XX1234 on 29-11-26 10:30:00 IST to VPA merchant@axisbank. " +
            "UPI Ref No. 123456789012."

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("1000.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("123456789012", parsed.upiRefId)
    }

    @Test
    fun kotakDebitSms_isParsed() {
        val sms = "Sent Rs.500 from Kotak Bank AC X1234 to merchant@kotak on 29-11-26. UPI Ref 123456789012"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("500.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("123456789012", parsed.upiRefId)
        assertEquals("merchant@kotak", parsed.vpa)
    }

    @Test
    fun suryodayCardSpendWithoutUpiRail_isParsed() {
        val sms = "Rs 111.05 spent on Stable Money Suryoday SFB CC 3786 on 13-12-2026 at 21:46:08. " +
            "Avlb Rs 43515.02 Not you SMS BLOCK CC 3786 to 7669709898. " +
            "Convert to EMI? visit: https://icc.suryoday.bank.in/wp/emi"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("111.05", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertNull(parsed.vpa)
        assertEquals("Stable Money Suryoday SFB CC 3786", parsed.merchantOrVpa)
    }

    @Test
    fun hdfcCreditCardUpiSpend_isParsed() {
        val sms = "A transaction of Rs. 276.39 was made using your HDFC Bank Pixel Play Credit Card " +
            "at zomato.eternaltsp.payu@hdfcbank via UPI 620260190851 on 15/12/26 at 21:37. " +
            "Not you? Block your Card: https://1.hdfc.bank.in/HDFCBK/s/5X6BPYmq or " +
            "SMS BLOCKPCC 0516 to 8433642286"

        val parsed = SmsTransactionFilter.parse(sms)!!

        assertEquals("276.39", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("620260190851", parsed.upiRefId)
        assertEquals("zomato.eternaltsp.payu@hdfcbank", parsed.vpa)
    }

    @Test
    fun lenientParser_acceptsAMessageTheStrictFilterRejects() {
        // No debit/credit verb at all: the strict filter drops it, the picker must not.
        val sms = "Your HDFC Bank Pixel Play Credit Card statement shows a transaction of " +
            "Rs. 276.39 at zomato on 15/12/26 at 21:37."

        assertNull(SmsTransactionFilter.parse(sms))

        val parsed = SmsTransactionFilter.parseLenient(sms)!!

        assertEquals("276.39", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }

    @Test
    fun lenientParser_keepsADetectedCreditDirection() {
        val parsed = SmsTransactionFilter.parseLenient(
            "Rs 500.00 received from HDFC Bank as a reward on your card."
        )!!

        assertEquals(TransactionDirection.CREDIT, parsed.direction)
    }

    @Test
    fun lenientParser_stillRequiresAnAmount() {
        assertNull(
            SmsTransactionFilter.parseLenient(
                "Your HDFC Bank Credit Card statement for December is now available."
            )
        )
    }

    @Test
    fun priceOnlyPromotion_isIgnored() {
        assertNull(SmsTransactionFilter.parse("Get Rs 111.05 off on your next order. Offer valid today."))
    }

    @Test
    fun otpSms_isIgnored() {
        assertNull(SmsTransactionFilter.parse("123456 is your OTP for UPI transaction. Do not share."))
    }

    @Test
    fun failedTransaction_isIgnored() {
        assertNull(
            SmsTransactionFilter.parse("Rs.500.00 debited from a/c XX1234. UPI transaction failed.")
        )
    }

    @Test
    fun balanceAlert_isIgnored() {
        assertNull(
            SmsTransactionFilter.parse("Your a/c XX1234 available balance is Rs.10000. UPI")
        )
    }

    @Test
    fun promotionalSms_isIgnored() {
        assertNull(
            SmsTransactionFilter.parse("Get 10% cashback on UPI payments. Offer valid today.")
        )
    }

    @Test
    fun maskAccountNumbers_replacesDigits() {
        assertEquals("A/c XXXX debited", SmsTransactionFilter.maskAccountNumbers("A/c XX1234 debited"))
    }

    @Test
    fun senderLabel_prefersBankCode() {
        assertEquals("SSFBNK", senderLabel("AD-SSFBNK-T"))
        assertEquals("HDFCBK", senderLabel("VK-HDFCBK-S"))
        assertEquals("Suryoday Bank", senderLabel("Suryoday Bank"))
        assertEquals("SMS", senderLabel("  "))
    }
}
