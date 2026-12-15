package com.example.upispeaker.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.upispeaker.ai.CategorizationInput
import com.example.upispeaker.ai.InstantKeywordCategorizer
import com.example.upispeaker.ai.MerchantGraph
import com.example.upispeaker.ai.PendingCategorizationProcessor
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.CategorizationStatus
import com.example.upispeaker.data.TransactionCategory
import com.example.upispeaker.data.TransactionDirection
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.parsing.SmsTransactionFilter
import com.example.upispeaker.parsing.TransactionTextHints
import com.example.upispeaker.parsing.senderLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Background capture only: this service never runs the AI model (AICore blocks
 * notification listeners). It checks learned merchant rules, applies the instant
 * keyword categorizer, and stores the row as PENDING_AI;
 * [PendingCategorizationProcessor] runs Gemini Nano when the app is in the foreground.
 */
class UpiNotificationService : NotificationListenerService(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var isTtsInitialized = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val keywordCategorizer = InstantKeywordCategorizer()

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

    /** Path A: UPI app notifications (Paytm, PhonePe, Google Pay, ...). Credits only. */
    private fun handleUpiAppNotification(packageName: String, sbn: StatusBarNotification) {
        val message = notificationMessage(sbn)
        val direction = SmsTransactionFilter.detectDirection(message) ?: return
        // Credits come from UPI apps, debits from bank SMS: one source per direction
        // means the same payment can never be captured twice.
        if (direction != TransactionDirection.CREDIT) return
        val amount = SmsTransactionFilter.extractAmount(message) ?: return
        val appName = targetApps[packageName] ?: packageName

        speak(appName, amount)

        save(
            appName = appName,
            amount = amount,
            direction = direction,
            rawInterceptedText = message,
            timestamp = sbn.postTime
        )
    }

    /** Path B: bank SMS notifications, no READ_SMS permission required. Debits only. */
    private fun handleSmsNotification(sbn: StatusBarNotification) {
        val (title, body) = notificationTitleAndBody(sbn)
        val parsed = SmsTransactionFilter.parse(body) ?: return
        if (parsed.direction != TransactionDirection.DEBIT) return
        val bankId = senderLabel(title)

        save(
            appName = bankId,
            amount = parsed.amount,
            direction = parsed.direction,
            rawInterceptedText = parsed.maskedMessage,
            timestamp = sbn.postTime,
            upiRefId = parsed.upiRefId,
            vpa = parsed.vpa,
            merchantOrVpa = parsed.merchantOrVpa
        )
    }

    private fun save(
        appName: String,
        amount: String,
        direction: TransactionDirection,
        rawInterceptedText: String,
        timestamp: Long,
        upiRefId: String? = null,
        vpa: String? = null,
        merchantOrVpa: String? = null
    ) {
        serviceScope.launch {
            val database = AppDatabase.getDatabase(applicationContext)
            val dao = database.transactionDao()
            val ruleDao = database.merchantRuleDao()

            // A UPI app notification and the bank SMS often describe the same payment.
            val existing = upiRefId?.let { dao.findByUpiRefId(it) }
                ?: dao.findRecentDuplicate(direction.name, amount, timestamp, DUPLICATE_WINDOW_MS)

            if (existing != null) {
                dao.update(
                    existing.copy(
                        upiRefId = existing.upiRefId ?: upiRefId,
                        vpa = existing.vpa ?: vpa
                    )
                )
                return@launch
            }

            val sourceApp = if (direction == TransactionDirection.CREDIT) appName else null
            val hint = merchantOrVpa ?: TransactionTextHints.extractName(rawInterceptedText, direction)
            val input = CategorizationInput(
                direction = direction,
                merchantOrVpa = hint ?: vpa,
                rawMessage = rawInterceptedText,
                sourceApp = sourceApp
            )
            // The graph resolves VPAs, aliases and token matches, not just one exact key.
            val learned = MerchantGraph(ruleDao.getAllRules()).resolve(input)

            // No learned merchant: give the row an immediate keyword category and queue it for AI.
            val keyword = if (learned == null) keywordCategorizer.categorize(input) else null

            val isDebit = direction == TransactionDirection.DEBIT
            dao.insert(
                UpiTransaction(
                    appName = appName,
                    sourceApp = sourceApp,
                    amount = amount,
                    rawInterceptedText = rawInterceptedText,
                    direction = direction.name,
                    merchantName = if (isDebit) {
                        learned?.displayName ?: keyword?.merchantName ?: hint
                    } else {
                        null
                    },
                    senderName = if (isDebit) {
                        null
                    } else {
                        learned?.displayName ?: hint ?: keyword?.merchantName
                    },
                    vpa = vpa,
                    upiRefId = upiRefId,
                    category = learned?.category?.name
                        ?: keyword?.category?.name
                        ?: TransactionCategory.MONEY_TRANSFER.name,
                    categorizationStatus = if (learned != null) {
                        CategorizationStatus.RULE_MATCHED.name
                    } else {
                        CategorizationStatus.PENDING_AI.name
                    },
                    aiEngineUsed = if (learned != null) {
                        UpiTransaction.AI_ENGINE_RULE
                    } else {
                        UpiTransaction.AI_ENGINE_KEYWORD
                    },
                    timestamp = timestamp
                )
            )
            // Track usage so a node can earn auto-apply and outrank weaker candidates.
            learned?.let {
                ruleDao.recordRuleUse(it.normalizedKey, System.currentTimeMillis())
            }
        }
    }

    private fun speak(appName: String, amount: String) {
        if (!isTtsInitialized) return
        val speakName = if (appName.contains("Paytm", ignoreCase = true)) "Pay T M" else appName
        val spokenAmount = amount.toDoubleOrNull()?.toLong()?.toString() ?: amount
        tts.speak(
            "Rupees $spokenAmount received on $speakName",
            TextToSpeech.QUEUE_ADD,
            null,
            null
        )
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
    }
}
