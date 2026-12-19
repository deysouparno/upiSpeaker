package com.example.upispeaker.core.txinterceptor.parsing

import android.content.Context
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** One received SMS. [parsed] is null only for a message the strict filter rejected. */
data class InboxSms(
    val sender: String,
    val body: String,
    val timestamp: Long,
    val parsed: ParsedSmsTransaction?
)

/**
 * Turns a bank sender ID into a readable label: "AD-SSFBNK-T" -> "SSFBNK",
 * "VK-HDFCBK-S" -> "HDFCBK". The transaction SMS and the notification listener
 * both use this so a bank looks the same however the row was captured.
 */
fun senderLabel(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "SMS"
    // Plain addresses (phone numbers, saved contact names) are already readable.
    if ('-' !in trimmed) return trimmed
    val tokens = trimmed.split('-', ' ', ':').map { it.trim() }.filter { it.isNotEmpty() }
    return tokens.maxByOrNull { it.length } ?: trimmed
}

/**
 * Reads the SMS inbox. This needs the READ_SMS runtime permission, which is why it is
 * only touched from the foreground import screen, never from the notification listener.
 */
object SmsInboxReader {

    /**
     * @param includeUnparsed keep messages the strict filter rejected. The picker's
     * "all messages" view needs them so a new bank wording can still be imported.
     */
    suspend fun load(
        context: Context,
        limit: Int = 300,
        includeUnparsed: Boolean = false
    ): List<InboxSms> =
        withContext(Dispatchers.IO) {
            val rows = query(context, "${Telephony.Sms.DATE} DESC LIMIT $limit")
                ?: query(context, "${Telephony.Sms.DATE} DESC")
                ?: return@withContext emptyList()

            rows.mapNotNull { row ->
                val parsed = SmsTransactionFilter.parse(row.body)
                if (parsed == null && !includeUnparsed) return@mapNotNull null
                InboxSms(
                    sender = row.sender,
                    body = row.body,
                    timestamp = row.timestamp,
                    parsed = parsed
                )
            }
        }

    private data class Row(val sender: String, val body: String, val timestamp: Long)

    private fun query(context: Context, sortOrder: String): List<Row>? = try {
        context.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null,
            null,
            sortOrder
        )?.use { cursor ->
            val senderIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
            val bodyIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
            val dateIndex = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
            buildList {
                while (cursor.moveToNext()) {
                    val body = cursor.getString(bodyIndex) ?: continue
                    add(
                        Row(
                            sender = cursor.getString(senderIndex).orEmpty(),
                            body = body,
                            timestamp = cursor.getLong(dateIndex)
                        )
                    )
                }
            }
        }
    } catch (e: Exception) {
        null
    }
}
