package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsTransactionFilterTest {

    private fun auto(text: String): ParsedSmsTransaction? =
        (SmsTransactionFilter.classify(text) as? SmsClassification.AutoAdd)?.transaction

    private fun review(text: String, learnedSender: Boolean = false): SmsReviewCandidate? =
        (SmsTransactionFilter.classify(text, learnedSender = learnedSender)
            as? SmsClassification.NeedsReview)?.candidate

    // --- Existing bank fixtures ---------------------------------------------

    @Test
    fun hdfcDebitSms_isParsedAndMasked() {
        val sms = "Dear Customer, Rs.1500.00 debited from a/c XX1234 on 29-11-26 to VPA swiggy@ybl " +
            "(UPI Ref No 123456789012). Avl Bal: Rs.10,000.00"

        val parsed = auto(sms)!!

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

        val parsed = auto(sms)!!

        assertEquals("500.00", parsed.amount)
        assertEquals(TransactionDirection.CREDIT, parsed.direction)
        assertEquals("987654321098", parsed.upiRefId)
        assertEquals("rahul@oksbi", parsed.vpa)
    }

    @Test
    fun iciciDebitSms_isParsed() {
        val sms = "Dear Customer, Rs.250.00 has been debited from your account XX1234 on 29-Nov-26 " +
            "to VPA merchant@icici. UPI: 111222333444. Avl Bal Rs.5000"

        val parsed = auto(sms)!!

        assertEquals("250.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("111222333444", parsed.upiRefId)
        assertEquals("merchant@icici", parsed.vpa)
    }

    @Test
    fun axisDebitSms_isParsed() {
        val sms = "Rs.1000.00 debited from A/c XX1234 on 29-11-26 10:30:00 IST to VPA merchant@axisbank. " +
            "UPI Ref No. 123456789012."

        val parsed = auto(sms)!!

        assertEquals("1000.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("123456789012", parsed.upiRefId)
    }

    @Test
    fun kotakDebitSms_isParsed() {
        val sms = "Sent Rs.500 from Kotak Bank AC X1234 to merchant@kotak on 29-11-26. UPI Ref 123456789012"

        val parsed = auto(sms)!!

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

        val parsed = auto(sms)!!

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

        val parsed = auto(sms)!!

        assertEquals("276.39", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
        assertEquals("620260190851", parsed.upiRefId)
        assertEquals("zomato.eternaltsp.payu@hdfcbank", parsed.vpa)
    }

    // --- Amount formats ------------------------------------------------------

    @Test
    fun rupeeSymbolInrAndRs_areAllAccepted() {
        assertEquals("1500.00", auto("₹1,500.00 debited from a/c XX1234")?.amount)
        assertEquals("250.00", auto("INR 250 debited from a/c XX1234")?.amount)
        assertEquals("300.00", auto("Rs. 300 debited from a/c XX1234")?.amount)
    }

    @Test
    fun indianCommaGrouping_isValid() {
        assertEquals("123456.78", auto("Rs 1,23,456.78 debited from a/c XX1234")?.amount)
    }

    @Test
    fun westernCommaGrouping_isValid() {
        assertEquals("123456.78", auto("Rs 123,456.78 debited from a/c XX1234")?.amount)
    }

    @Test
    fun malformedGrouping_isNeverAutoAdded() {
        val candidate = review("Rs 1,23,45 debited from a/c XX1234")

        assertNull(auto("Rs 1,23,45 debited from a/c XX1234"))
        assertNotNull(candidate)
        assertEquals(SmsReviewReason.PAYMENT_LIKE_UNCLASSIFIED, candidate!!.reason)
    }

    @Test
    fun amounts_areNormalizedToTwoDecimals() {
        assertEquals("1500.50", auto("Rs 1500.5 debited from a/c XX1234")?.amount)
        assertEquals("1500.00", auto("Rs 1500 debited from a/c XX1234")?.amount)
    }

    @Test
    fun normalizeAmount_rejectsInvalidValues() {
        assertEquals("123456.78", SmsTransactionFilter.normalizeAmount("1,23,456.78"))
        assertEquals("123456.78", SmsTransactionFilter.normalizeAmount("123,456.78"))
        assertNull(SmsTransactionFilter.normalizeAmount("1,23,45"))
        assertNull(SmsTransactionFilter.normalizeAmount("0"))
        assertNull(SmsTransactionFilter.normalizeAmount("-5"))
        assertNull(SmsTransactionFilter.normalizeAmount("12.999"))
    }

    // --- Amount selection ----------------------------------------------------

    @Test
    fun availableBalance_isExcludedWhenTransactionAmountExists() {
        val parsed = auto("Rs 500 debited from a/c XX1234. Avl Bal Rs 10,000.00")!!

        assertEquals("500.00", parsed.amount)
    }

    @Test
    fun multiplePlausibleAmounts_goToReview() {
        val candidate = review("Rs 500 debited from a/c XX1234 and Rs 200 spent at shop")!!

        assertEquals(SmsReviewReason.MULTIPLE_AMOUNTS, candidate.reason)
        assertNull(candidate.direction)
    }

    @Test
    fun utrDateAndAccountBeforeAmount_areNotMistakenForTheAmount() {
        val parsed = auto("Ref 123456789012 dated 29-11-26 A/c XX1234: Rs 500 debited")!!

        assertEquals("500.00", parsed.amount)
        assertEquals("123456789012", parsed.upiRefId)
    }

    @Test
    fun unmarkedNumber_goesToReviewInsteadOfAutoAdd() {
        val candidate = review("500 debited from a/c XX1234")!!

        assertEquals("500.00", candidate.amount)
        assertEquals(TransactionDirection.DEBIT, candidate.direction)
        assertEquals(SmsReviewReason.UNMARKED_AMOUNT, candidate.reason)
    }

    @Test
    fun datesAreNotMistakenForBareAmounts() {
        val candidate = review("on 29-11-26 750 debited from a/c XX1234")!!

        assertEquals("750.00", candidate.amount)
    }

    @Test
    fun extractAmount_returnsNullWhenMoreThanOnePaymentAmountExists() {
        assertNull(SmsTransactionFilter.extractAmount("Rs 500 debited and Rs 200 spent"))
    }

    // --- Direction -----------------------------------------------------------

    @Test
    fun unknownDirection_isNeverDefaultedToDebit() {
        val candidate = review("Rs 500 UPI payment at Amazon")!!

        assertNull(candidate.direction)
        assertEquals(SmsReviewReason.MISSING_DIRECTION, candidate.reason)
    }

    @Test
    fun conflictingDirection_goesToReview() {
        val candidate = review("Rs 500 credited and debited on your account")!!

        assertEquals(SmsReviewReason.CONFLICTING_DIRECTION, candidate.reason)
        assertNull(candidate.direction)
    }

    @Test
    fun directionIsAssociatedWithTheSelectedAmount() {
        // "credited" belongs to the balance clause, not to the Rs 500 payment.
        val parsed = auto(
            "Rs 500 debited from a/c XX1234. Avl Bal Rs 1000 credited by bank."
        )!!

        assertEquals("500.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }

    @Test
    fun cardWordingWithoutCardContext_isNotDebit() {
        val candidate = review("Rs 500 was made using UPI at Amazon")!!

        assertNull(candidate.direction)
        assertEquals(SmsReviewReason.MISSING_DIRECTION, candidate.reason)
    }

    @Test
    fun cardWordingWithCardContext_isDebit() {
        val parsed = auto(
            "A transaction of Rs 500 was made using your HDFC Credit Card at Amazon"
        )!!

        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }

    // --- Rejections ----------------------------------------------------------

    @Test
    fun priceOnlyPromotion_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify("Get Rs 111.05 off on your next order. Offer valid today.")
        )
    }

    @Test
    fun otpSms_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "123456 is your OTP for UPI transaction. Do not share."
            )
        )
    }

    @Test
    fun otpWithAmountButNoTransaction_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Use OTP 123456 to verify your payment of Rs 500"
            )
        )
    }

    @Test
    fun purchaseWithOtpFooter_isStillParsed() {
        val parsed = auto("Rs 500 debited from a/c XX1234. Never share OTP with anyone.")!!

        assertEquals("500.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }

    @Test
    fun failedTransaction_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Rs.500.00 debited from a/c XX1234. UPI transaction failed."
            )
        )
    }

    @Test
    fun declinedTransaction_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Rs 500 debited from a/c XX1234. Transaction declined by bank."
            )
        )
    }

    @Test
    fun refund_isCreditNotFailure() {
        val parsed = auto("Rs 500 refunded and credited to your account. UPI Ref 123456789012")!!

        assertEquals(TransactionDirection.CREDIT, parsed.direction)
        assertEquals("500.00", parsed.amount)
        assertEquals("123456789012", parsed.upiRefId)
    }

    @Test
    fun reversalOfDebit_isReviewNotSilentFailure() {
        val candidate = review("Rs 500 debited from a/c XX1234. Transaction reversed.")!!

        assertEquals(SmsReviewReason.CONFLICTING_DIRECTION, candidate.reason)
    }

    @Test
    fun reversalWithoutAnExplicitCreditVerb_goesToReview() {
        val candidate = review("Rs 500 reversed to your account")!!

        assertEquals(SmsReviewReason.REFUND_UNCERTAIN, candidate.reason)
        assertEquals(TransactionDirection.CREDIT, candidate.direction)
    }

    @Test
    fun failedRefund_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify("Rs 500 refund failed. Amount not credited.")
        )
    }

    @Test
    fun promotionalSms_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Get 10% cashback on UPI payments. Offer valid today."
            )
        )
    }

    @Test
    fun balanceAlert_isIgnored() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify("Your a/c XX1234 available balance is Rs.10000. UPI")
        )
    }

    @Test
    fun notYouSecurityFooter_doesNotRejectARealPurchase() {
        val parsed = auto("Rs 250 debited from a/c XX1234. Not you? Block your card.")!!

        assertEquals("250.00", parsed.amount)
        assertEquals(TransactionDirection.DEBIT, parsed.direction)
    }

    // --- References and identity --------------------------------------------

    @Test
    fun labeledReferences_areExtracted_unlabeledNumbersAreNot() {
        assertEquals(
            "123456789012",
            SmsTransactionFilter.extractUpiRefId("UPI Ref No 123456789012")
        )
        assertEquals("123456789012", SmsTransactionFilter.extractUpiRefId("UTR 123456789012"))
        assertEquals("123456789012", SmsTransactionFilter.extractUpiRefId("RRN: 123456789012"))
        assertNull(SmsTransactionFilter.extractUpiRefId("Your account 123456789012 was updated"))
        assertNull(SmsTransactionFilter.extractUtr("random 123456789012 text"))
    }

    @Test
    fun vpaExtraction_isBounded() {
        val normal = auto("Rs 500 debited to VPA shop@okhdfcbank")!!
        assertEquals("shop@okhdfcbank", normal.vpa)

        val tooLong = "a".repeat(70) + "@okhdfcbank"
        assertNull(auto("Rs 500 debited to VPA $tooLong")?.vpa)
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

    // --- Learned sender rules ------------------------------------------------

    @Test
    fun learnedSender_neverTurnsABareNumberIntoAnAutoAdd() {
        assertNull(auto("500 debited from a/c XX1234"))
        val candidate = review("500 debited from a/c XX1234", learnedSender = true)

        assertNotNull(candidate)
        assertEquals("500.00", candidate!!.amount)
        assertEquals(TransactionDirection.DEBIT, candidate.direction)
    }

    @Test
    fun learnedSender_doesNotBypassOtp() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "123456 is your OTP for UPI. Never share.",
                learnedSender = true
            )
        )
    }

    @Test
    fun learnedSender_doesNotBypassFailure() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Rs 500 debited from a/c XX1234. Transaction failed.",
                learnedSender = true
            )
        )
    }

    @Test
    fun learnedSender_doesNotBypassBalanceCheck() {
        assertEquals(
            SmsClassification.Ignored,
            SmsTransactionFilter.classify(
                "Available balance Rs 500",
                learnedSender = true
            )
        )
    }

    @Test
    fun learnedSender_doesNotInventADirection() {
        val candidate = review("Rs 500 UPI payment at Amazon", learnedSender = true)

        assertNotNull(candidate)
        assertNull(candidate!!.direction)
    }
}
