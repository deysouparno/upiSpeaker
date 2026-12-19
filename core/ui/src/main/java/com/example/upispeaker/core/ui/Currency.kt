package com.example.upispeaker.core.ui

import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.UpiTransaction
import java.text.NumberFormat
import java.util.Locale

private val IndiaLocale = Locale("en", "IN")

/** Formats an amount with Indian digit grouping, e.g. 360112.0 -> "₹3,60,112.00". */
fun formatCurrency(amount: Double, decimals: Int = 2): String {
    val format = NumberFormat.getNumberInstance(IndiaLocale).apply {
        minimumFractionDigits = decimals
        maximumFractionDigits = decimals
    }
    return "₹${format.format(amount)}"
}

/** Drops the decimals when the amount is whole, e.g. "₹6,667" vs "₹6,667.50". */
fun formatCurrencyCompact(amount: Double): String =
    formatCurrency(amount, if (amount % 1.0 == 0.0) 0 else 2)

fun UpiTransaction.amountValue(): Double = amount.toDoubleOrNull() ?: 0.0

fun UpiTransaction.categoryEnum(): TransactionCategory =
    runCatching { TransactionCategory.valueOf(category) }
        .getOrDefault(TransactionCategory.MONEY_TRANSFER)
