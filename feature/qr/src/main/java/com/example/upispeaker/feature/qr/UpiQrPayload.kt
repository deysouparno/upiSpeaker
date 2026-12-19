package com.example.upispeaker.feature.qr

import android.net.Uri

/**
 * Builds standard UPI deep-link payloads, the same format every UPI app understands:
 *
 * ```
 * upi://pay?pa=<upiId>&pn=<payeeName>&cu=INR[&am=<amount>]
 * ```
 *
 * The amount is optional: when it is absent the payer types it in their own app.
 */
object UpiQrPayload {

    fun build(upiId: String, payeeName: String, amount: String? = null): String {
        val base = buildString {
            append("upi://pay?pa=")
            append(Uri.encode(upiId.trim()))
            append("&pn=")
            append(Uri.encode(payeeName.trim()))
            append("&cu=INR")
        }
        val cleanAmount = amount?.trim()?.takeIf { it.isNotEmpty() } ?: return base
        return "$base&am=${Uri.encode(cleanAmount)}"
    }
}
