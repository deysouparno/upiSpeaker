package com.example.upispeaker.core.txinterceptor.parsing

import com.example.upispeaker.core.database.TransactionDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Small labelled corpus of the sender/template formats this parser explicitly supports.
 *
 * The precision target is scoped to this corpus - it is not a promise for every bank.
 * Ambiguous formats are deliberately expected to stay in review instead of being
 * auto-added to raise volume.
 */
class SmsParserCorpusTest {

    private data class Label(
        val bank: String,
        val text: String,
        val amount: String,
        val direction: TransactionDirection
    )

    private val supported = listOf(
        Label(
            "HDFC-debit",
            "Dear Customer, Rs.1500.00 debited from a/c XX1234 on 29-11-26 to VPA swiggy@ybl " +
                "(UPI Ref No 123456789012). Avl Bal: Rs.10,000.00",
            "1500.00", TransactionDirection.DEBIT
        ),
        Label(
            "SBI-credit",
            "Dear Customer, Your a/c no. XXXXXXXX1234 is credited by Rs.500.00 on 29Nov26 " +
                "from VPA rahul@oksbi (UPI Ref No 987654321098). SBI",
            "500.00", TransactionDirection.CREDIT
        ),
        Label(
            "ICICI-debit",
            "Dear Customer, Rs.250.00 has been debited from your account XX1234 on 29-Nov-26 " +
                "to VPA merchant@icici. UPI: 111222333444. Avl Bal Rs.5000",
            "250.00", TransactionDirection.DEBIT
        ),
        Label(
            "Axis-debit",
            "Rs.1000.00 debited from A/c XX1234 on 29-11-26 10:30:00 IST to VPA " +
                "merchant@axisbank. UPI Ref No. 123456789012.",
            "1000.00", TransactionDirection.DEBIT
        ),
        Label(
            "Kotak-debit",
            "Sent Rs.500 from Kotak Bank AC X1234 to merchant@kotak on 29-11-26. " +
                "UPI Ref 123456789012",
            "500.00", TransactionDirection.DEBIT
        ),
        Label(
            "Suryoday-card",
            "Rs 111.05 spent on Stable Money Suryoday SFB CC 3786 on 13-12-2026 at 21:46:08. " +
                "Avlb Rs 43515.02 Not you SMS BLOCK CC 3786 to 7669709898.",
            "111.05", TransactionDirection.DEBIT
        ),
        Label(
            "HDFC-credit-card",
            "A transaction of Rs. 276.39 was made using your HDFC Bank Pixel Play Credit Card " +
                "at zomato.eternaltsp.payu@hdfcbank via UPI 620260190851 on 15/12/26 at 21:37. " +
                "Not you? Block your Card.",
            "276.39", TransactionDirection.DEBIT
        ),
        Label(
            "Indian-grouping",
            "₹1,23,456.78 debited from a/c XX1234",
            "123456.78", TransactionDirection.DEBIT
        ),
        Label(
            "INR-credit",
            "INR 250 credited to a/c XX1234",
            "250.00", TransactionDirection.CREDIT
        ),
        Label(
            "Card-spend",
            "Rs. 99.5 spent on Amazon using HDFC Credit Card",
            "99.50", TransactionDirection.DEBIT
        ),
        Label(
            "With-balance",
            "Rs 500 debited from a/c XX1234. Avl Bal Rs 1000",
            "500.00", TransactionDirection.DEBIT
        ),
        Label(
            "VPA-credit",
            "Your a/c XX1234 is credited by Rs.1,000.00 from VPA rahul@oksbi",
            "1000.00", TransactionDirection.CREDIT
        ),
        Label(
            "Paid-to-merchant",
            "Rs 1,000 paid to merchant@ybl UPI Ref 123456789012",
            "1000.00", TransactionDirection.DEBIT
        ),
        Label(
            "Payment-received",
            "Payment of Rs 450 received from John",
            "450.00", TransactionDirection.CREDIT
        ),
        Label(
            "Transferred",
            "Rs 200 transferred from a/c XX1234 to VPA shop@icici",
            "200.00", TransactionDirection.DEBIT
        ),
        Label(
            "ATM-withdrawal",
            "Rs 75.25 withdrawn from ATM using card",
            "75.25", TransactionDirection.DEBIT
        ),
        Label(
            "Deposit",
            "Rs 10,000 deposited in your account",
            "10000.00", TransactionDirection.CREDIT
        ),
        Label(
            "Debit-card-spend",
            "Card transaction of Rs 120 was made using your Debit Card at shop",
            "120.00", TransactionDirection.DEBIT
        ),
        Label(
            "Otp-footer",
            "Rs 500 debited from a/c XX1234. Never share OTP with anyone.",
            "500.00", TransactionDirection.DEBIT
        ),
        Label(
            "Refund-credit",
            "Rs 500 refunded and credited to your account",
            "500.00", TransactionDirection.CREDIT
        ),
        Label(
            "Security-footer",
            "Rs 500 debited from a/c XX1234. Not you? Block your card.",
            "500.00", TransactionDirection.DEBIT
        ),
        Label(
            "Deducted-SIP",
            "Rs 1,500.00 deducted for SIP",
            "1500.00", TransactionDirection.DEBIT
        )
    )

    /** Payment-like or noise messages that must never be auto-added. */
    private val mustNotAutoAdd = listOf(
        "123456 is your OTP for UPI transaction. Do not share.",
        "Use OTP 123456 to verify your payment of Rs 500",
        "Rs.500.00 debited from a/c XX1234. UPI transaction failed.",
        "Rs 500 debited from a/c XX1234. Transaction declined by bank.",
        "Get Rs 111.05 off on your next order. Offer valid today.",
        "Get 10% cashback on UPI payments. Offer valid today.",
        "Your a/c XX1234 available balance is Rs.10000. UPI",
        "Your HDFC Bank Credit Card statement for December is now available.",
        "Rs 500 UPI payment at Amazon",
        "Rs 500 credited and debited on your account",
        "Rs 500 debited from a/c XX1234 and Rs 200 spent at shop",
        "Rs 1,23,45 debited from a/c XX1234",
        "500 debited from a/c XX1234",
        "Rs 500 was made using UPI at Amazon",
        "Rs 500 refund failed. Amount not credited.",
        "Rs 500 debited from a/c XX1234. Transaction reversed."
    )

    @Test
    fun supportedFormats_meetThe99PercentPrecisionTarget() {
        val autoAdded = supported.mapNotNull { label ->
            val result = SmsTransactionFilter.classify(label.text)
            if (result is SmsClassification.AutoAdd) label to result.transaction else null
        }
        val correct = autoAdded.count { (label, parsed) ->
            parsed.amount == label.amount && parsed.direction == label.direction
        }
        val precision = if (autoAdded.isEmpty()) 0.0 else correct.toDouble() / autoAdded.size
        val coverage = autoAdded.size.toDouble() / supported.size
        val missed = supported.size - autoAdded.size

        assertEquals(
            "Every supported format must auto-add exactly once",
            0,
            missed
        )
        assertTrue(
            "Precision was $precision on ${autoAdded.size} auto-adds",
            precision >= 0.99
        )
        assertEquals("All supported formats are covered", 1.0, coverage, 0.0)
    }

    @Test
    fun ambiguousOrNoiseMessages_areNeverAutoAdded() {
        val falsePositives = mustNotAutoAdd.filter {
            SmsTransactionFilter.classify(it) is SmsClassification.AutoAdd
        }

        assertEquals("These must never auto-add: $falsePositives", emptyList<String>(), falsePositives)
    }
}
