package com.example.upispeaker

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.upispeaker.data.AiStatus
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

class UpiNotificationService : NotificationListenerService(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var isTtsInitialized = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keywordCategorizer = InstantKeywordCategorizer()

    /** When true, outgoing (debit) payments are announced aloud as well. */
    private var speakSentPayments = false

    private val targetApps = mapOf(
        "net.one97.paytm" to "Paytm",
        "net.one97.paytm.business" to "Paytm Business",
        "com.phonepe.app" to "PhonePe",
        "com.phonepe.app.business" to "PhonePe Business",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.google.android.apps.nbu.paisa.merchant" to "Google Pay Business"
    )

    private val smsAppPackages = setOf(
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
        "com.android.mms",
        "com.oneplus.mms",
        "com.microsoft.android.smsorganizer"
    )

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("en", "IN"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Language not supported")
            } else {
                isTtsInitialized = true
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        Log.d("UpiNotificationService", "onNotificationPosted pkg=$packageName")
        when {
            targetApps.containsKey(packageName) -> handleUpiAppNotification(packageName, sbn)
            smsAppPackages.contains(packageName) -> handleSmsNotification(sbn)
        }
    }

    /** Path A: UPI app notifications (Paytm, PhonePe, Google Pay, ...). */
    private fun handleUpiAppNotification(packageName: String, sbn: StatusBarNotification) {
        val message = notificationMessage(sbn)
        val direction = SmsTransactionFilter.detectDirection(message) ?: return
        // Credits come from UPI apps, debits from bank SMS: one source per direction
        // means the same payment can never be captured twice.
        if (direction != TransactionDirection.CREDIT) return
        val amount = SmsTransactionFilter.extractAmount(message) ?: return

        persist(
            appName = targetApps[packageName] ?: packageName,
            amount = amount,
            direction = direction,
            rawMessage = message,
            timestamp = sbn.postTime,
            senderName = CreditSenderExtractor.extract(message)
        )
    }

    /** Path B: bank SMS notifications, no READ_SMS permission required. */
    private fun handleSmsNotification(sbn: StatusBarNotification) {
        val (title, body) = notificationTitleAndBody(sbn)
        val parsed = SmsTransactionFilter.parse(body) ?: return
        if (parsed.direction != TransactionDirection.DEBIT) return
        val bankId = title.substringAfterLast('-').trim().ifBlank { "Bank SMS" }

        persist(
            appName = bankId,
            amount = parsed.amount,
            direction = parsed.direction,
            rawMessage = parsed.maskedMessage,
            timestamp = sbn.postTime,
            upiRefId = parsed.upiRefId,
            vpa = parsed.vpa,
            merchantOrVpa = parsed.merchantOrVpa
        )
    }

    private fun persist(
        appName: String,
        amount: String,
        direction: TransactionDirection,
        rawMessage: String,
        timestamp: Long,
        upiRefId: String? = null,
        vpa: String? = null,
        merchantOrVpa: String? = null,
        senderName: String? = null
    ) {
        serviceScope.launch {
            val dao = AppDatabase.getDatabase(applicationContext).transactionDao()

            // A UPI app notification and the bank SMS often describe the same payment.
            val existing = upiRefId?.let { dao.findByUpiRefId(it) }
                ?: dao.findRecentDuplicate(direction.name, amount, timestamp, DUPLICATE_WINDOW_MS)

            // Credits are incoming money: they are never categorized. Only debits
            // (bank SMS) go through keyword + AI categorization.
            val categorization = if (direction == TransactionDirection.DEBIT) {
                keywordCategorizer.categorize(
                    CategorizationInput(direction, merchantOrVpa ?: vpa, rawMessage)
                )
            } else {
                null
            }

            if (existing != null) {
                dao.update(
                    existing.copy(
                        upiRefId = existing.upiRefId ?: upiRefId,
                        vpa = existing.vpa ?: vpa,
                        merchantName = existing.merchantName ?: categorization?.merchantName,
                        category = if (categorization != null &&
                            existing.category in GENERIC_CATEGORIES &&
                            categorization.category.name !in GENERIC_CATEGORIES
                        ) {
                            categorization.category.name
                        } else {
                            existing.category
                        }
                    )
                )
                return@launch
            }

            dao.insert(
                UpiTransaction(
                    appName = appName,
                    amount = amount,
                    rawMessage = rawMessage,
                    direction = direction.name,
                    merchantName = categorization?.merchantName,
                    vpa = vpa,
                    upiRefId = upiRefId,
                    senderName = senderName,
                    category = categorization?.category?.name
                        ?: TransactionCategory.MONEY_TRANSFER.name,
                    aiStatus = if (direction == TransactionDirection.DEBIT) {
                        AiStatus.PENDING.name
                    } else {
                        AiStatus.COMPLETED.name
                    },
                    timestamp = timestamp
                )
            )

            if (direction == TransactionDirection.CREDIT || speakSentPayments) {
                speak(appName, amount, direction)
            }
        }
    }

    private fun speak(appName: String, amount: String, direction: TransactionDirection) {
        if (!isTtsInitialized) return
        val speakName = if (appName.contains("Paytm", ignoreCase = true)) "Pay T M" else appName
        val spokenAmount = amount.toDoubleOrNull()?.toLong()?.toString() ?: amount
        val speechText = if (direction == TransactionDirection.CREDIT) {
            "Rupees $spokenAmount received on $speakName"
        } else {
            "Rupees $spokenAmount sent via $speakName"
        }
        tts.speak(speechText, TextToSpeech.QUEUE_ADD, null, null)
    }

    private fun notificationMessage(sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras
        return listOf(
            Notification.EXTRA_TITLE,
            Notification.EXTRA_TEXT,
            Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_SUB_TEXT,
            Notification.EXTRA_INFO_TEXT
        )
            .mapNotNull { extras.getCharSequence(it)?.toString() }
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    private fun notificationTitleAndBody(sbn: StatusBarNotification): Pair<String, String> {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        return title to bigText.ifBlank { text }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        if (this::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }

    private companion object {
        const val DUPLICATE_WINDOW_MS = 90_000L
        val GENERIC_CATEGORIES = setOf(
            TransactionCategory.MONEY_TRANSFER.name,
            TransactionCategory.MISCELLANEOUS.name
        )
    }
}
