package com.example.upispeaker.core.txinterceptor.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.DEDUP_WINDOW_MS
import com.example.upispeaker.core.txinterceptor.IncomingPayment
import com.example.upispeaker.core.txinterceptor.PaymentMergePolicy
import com.example.upispeaker.core.txinterceptor.UpiCaptureListeners
import com.example.upispeaker.core.txinterceptor.parsing.SmsTransactionFilter
import com.example.upispeaker.core.txinterceptor.parsing.TransactionTextHints
import com.example.upispeaker.core.txinterceptor.parsing.senderLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Background capture only: this service parses UPI notifications and bank SMS
 * notifications and stores them. It never runs the AI model (AICore blocks
 * notification listeners) and never speaks: app-specific reactions are delivered to
 * [UpiCaptureListeners] registered by the host application.
 */
class UpiNotificationService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

        save(
            appName = appName,
            amount = amount,
            direction = direction,
            rawInterceptedText = message,
            timestamp = sbn.postTime,
            source = TransactionSource.UPI_NOTIFICATION,
            utrRef = SmsTransactionFilter.extractUtr(message),
            upiRefId = SmsTransactionFilter.extractUtr(message)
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
            source = TransactionSource.SMS_IMPORT,
            utrRef = parsed.upiRefId,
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
        source: TransactionSource,
        utrRef: String? = null,
        upiRefId: String? = null,
        vpa: String? = null,
        merchantOrVpa: String? = null
    ) {
        serviceScope.launch {
            val dao = AppDatabase.getDatabase(applicationContext).transactionDao()

            // Cross-source dedupe first: a UPI app credit often arrives after the same
            // payment was imported from a bank SMS by hand (or the bank SMS follows it).
            if (source == TransactionSource.UPI_NOTIFICATION &&
                direction == TransactionDirection.CREDIT
            ) {
                val incoming = IncomingPayment(
                    direction = direction.name,
                    amount = amount,
                    timestamp = timestamp,
                    source = source,
                    utrRef = utrRef
                )
                val utrMatch = utrRef?.let { dao.findByUtr(it) }
                val windowCandidate = dao.findMergeCandidate(
                    direction = direction.name,
                    amount = amount,
                    minTime = timestamp - DEDUP_WINDOW_MS,
                    maxTime = timestamp + DEDUP_WINDOW_MS,
                    source = TransactionSource.SMS_IMPORT.name,
                    referenceTime = timestamp
                )
                when (PaymentMergePolicy.decide(incoming, utrMatch, windowCandidate)) {
                    PaymentMergePolicy.Decision.SKIP_ALREADY_RECORDED -> return@launch

                    PaymentMergePolicy.Decision.MERGE -> {
                        val target = utrMatch ?: windowCandidate ?: return@launch
                        val merged = target.copy(
                            // The UPI app is the more precise name/icon for the payment.
                            appName = appName,
                            sourceApp = appName,
                            secondaryRawText = rawInterceptedText,
                            isMerged = true,
                            utrRef = target.utrRef ?: utrRef,
                            upiRefId = target.upiRefId ?: upiRefId,
                            vpa = target.vpa ?: vpa
                        )
                        dao.update(merged)
                        // Already recorded by the user: announce nothing (isNew = false).
                        UpiCaptureListeners.dispatch(merged, isNew = false)
                        return@launch
                    }

                    PaymentMergePolicy.Decision.INSERT -> Unit
                }
            }

            // Same-source duplicate: a UPI app notification and the bank SMS often
            // describe the same payment.
            val existing = upiRefId?.let { dao.findByUpiRefId(it) }
                ?: dao.findRecentDuplicate(direction.name, amount, timestamp, DUPLICATE_WINDOW_MS)

            if (existing != null) {
                val merged = existing.copy(
                    upiRefId = existing.upiRefId ?: upiRefId,
                    vpa = existing.vpa ?: vpa
                )
                dao.update(merged)
                UpiCaptureListeners.dispatch(merged, isNew = false)
                return@launch
            }

            val sourceApp = if (direction == TransactionDirection.CREDIT) appName else null
            val hint = merchantOrVpa
                ?: TransactionTextHints.extractName(rawInterceptedText, direction)
            val id = dao.insert(
                UpiTransaction(
                    appName = appName,
                    sourceApp = sourceApp,
                    amount = amount,
                    rawInterceptedText = rawInterceptedText,
                    source = source,
                    rawText = rawInterceptedText,
                    utrRef = utrRef,
                    direction = direction.name,
                    merchantName = if (direction == TransactionDirection.DEBIT) hint else null,
                    senderName = if (direction == TransactionDirection.CREDIT) hint else null,
                    vpa = vpa,
                    upiRefId = upiRefId,
                    category = TransactionCategory.MONEY_TRANSFER.name,
                    categorizationStatus = CategorizationStatus.PENDING_AI.name,
                    aiEngineUsed = UpiTransaction.AI_ENGINE_PENDING,
                    timestamp = timestamp
                )
            )
            val stored = dao.getById(id) ?: return@launch
            UpiCaptureListeners.dispatch(stored, isNew = true)
        }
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
        super.onDestroy()
    }

    private companion object {
        const val DUPLICATE_WINDOW_MS = 90_000L
    }
}
