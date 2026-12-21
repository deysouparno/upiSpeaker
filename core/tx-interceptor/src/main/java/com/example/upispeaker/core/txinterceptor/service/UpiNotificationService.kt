package com.example.upispeaker.core.txinterceptor.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.SmsReviewRetention
import com.example.upispeaker.core.database.TransactionCategory
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.TransactionSource
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.DEDUP_WINDOW_MS
import com.example.upispeaker.core.txinterceptor.IncomingPayment
import com.example.upispeaker.core.txinterceptor.PaymentMergePolicy
import com.example.upispeaker.core.txinterceptor.UpiCaptureListeners
import com.example.upispeaker.core.txinterceptor.parsing.SmsClassification
import com.example.upispeaker.core.txinterceptor.parsing.SmsReviewCandidate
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
 *
 * SMS text is never logged. A message the strict parser cannot classify safely is
 * stored as a masked review candidate instead of a transaction, and is not announced.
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
        when {
            targetApps.containsKey(packageName) -> {
                val appName = targetApps.getValue(packageName)
                serviceScope.launch { handleUpiAppNotification(appName, sbn) }
            }

            smsAppPackages.contains(packageName) -> {
                serviceScope.launch { handleSmsNotification(sbn) }
            }
        }
    }

    /** Path A: UPI app notifications (Paytm, PhonePe, Google Pay, ...). Credits only. */
    private suspend fun handleUpiAppNotification(appName: String, sbn: StatusBarNotification) {
        val message = notificationMessage(sbn)
        val direction = SmsTransactionFilter.detectDirection(message) ?: return
        // Credits come from UPI apps, debits from bank SMS: one source per direction
        // means the same payment can never be captured twice.
        if (direction != TransactionDirection.CREDIT) return
        val amount = SmsTransactionFilter.extractAmount(message) ?: return

        save(
            appName = appName,
            amount = amount,
            direction = direction,
            // Persist the masked form, never the raw notification body.
            rawInterceptedText = SmsTransactionFilter.maskAccountNumbers(message),
            timestamp = sbn.postTime,
            source = TransactionSource.UPI_NOTIFICATION,
            utrRef = SmsTransactionFilter.extractUtr(message),
            upiRefId = SmsTransactionFilter.extractUtr(message)
        )
    }

    /** Path B: bank SMS notifications, no READ_SMS permission required. */
    private suspend fun handleSmsNotification(sbn: StatusBarNotification) {
        val (title, body) = notificationTitleAndBody(sbn)
        if (body.isBlank()) return

        val database = AppDatabase.getDatabase(applicationContext)
        val sender = senderLabel(title)
        val learnedSender = database.smsSenderRuleDao().countForSender(sender) > 0

        when (val result = SmsTransactionFilter.classify(body, learnedSender = learnedSender)) {
            is SmsClassification.AutoAdd -> {
                val parsed = result.transaction
                save(
                    appName = sender,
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

            is SmsClassification.NeedsReview -> {
                enqueueReview(database, sender, result.candidate)
            }

            SmsClassification.Ignored -> Unit
        }
    }

    /**
     * Keeps a payment-like message for the user to inspect. Nothing is announced and no
     * transaction is created here: the row only becomes a payment after confirmation.
     */
    private suspend fun enqueueReview(
        database: AppDatabase,
        sender: String,
        candidate: SmsReviewCandidate
    ) {
        val dao = database.smsReviewDao()
        val now = System.currentTimeMillis()
        dao.deleteExpired(SmsReviewRetention.cutoff(now))
        if (dao.countDuplicate(sender, candidate.maskedMessage) > 0) return
        dao.insert(
            SmsReviewEntity(
                sender = sender,
                maskedBody = candidate.maskedMessage,
                suggestedAmount = candidate.amount,
                suggestedDirection = candidate.direction?.name,
                reason = candidate.reason.name,
                upiRefId = candidate.upiRefId,
                vpa = candidate.vpa,
                merchantOrVpa = candidate.merchantOrVpa,
                capturedAt = now
            )
        )
    }

    private suspend fun save(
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
        val dao = AppDatabase.getDatabase(applicationContext).transactionDao()

        // Cross-source dedupe: a UPI app notification and the bank SMS often describe
        // the same payment. The UTR wins; otherwise the same direction+amount inside the
        // shared window upgrades the existing row instead of inserting a duplicate.
        val incoming = IncomingPayment(
            direction = direction.name,
            amount = amount,
            timestamp = timestamp,
            source = source,
            utrRef = utrRef
        )
        val utrMatch = utrRef?.let { dao.findByUtr(it) }
        val oppositeSource = when (source) {
            TransactionSource.UPI_NOTIFICATION -> TransactionSource.SMS_IMPORT
            TransactionSource.SMS_IMPORT -> TransactionSource.UPI_NOTIFICATION
            else -> null
        }
        val windowCandidate = oppositeSource?.let { opposite ->
            dao.findMergeCandidate(
                direction = direction.name,
                amount = amount,
                minTime = timestamp - DEDUP_WINDOW_MS,
                maxTime = timestamp + DEDUP_WINDOW_MS,
                source = opposite.name,
                referenceTime = timestamp
            )
        }
        when (PaymentMergePolicy.decide(incoming, utrMatch, windowCandidate)) {
            PaymentMergePolicy.Decision.SKIP_ALREADY_RECORDED -> return

            PaymentMergePolicy.Decision.MERGE -> {
                val target = utrMatch ?: windowCandidate ?: return
                val merged = target.copy(
                    // The UPI app is the more precise name/icon for the payment.
                    appName = if (source == TransactionSource.UPI_NOTIFICATION) {
                        appName
                    } else {
                        target.appName
                    },
                    sourceApp = target.sourceApp
                        ?: appName.takeIf { direction == TransactionDirection.CREDIT },
                    secondaryRawText = target.secondaryRawText ?: rawInterceptedText,
                    isMerged = true,
                    utrRef = target.utrRef ?: utrRef,
                    upiRefId = target.upiRefId ?: upiRefId,
                    vpa = target.vpa ?: vpa
                )
                dao.update(merged)
                // Already recorded by the user: announce nothing (isNew = false).
                UpiCaptureListeners.dispatch(merged, isNew = false)
                return
            }

            PaymentMergePolicy.Decision.INSERT -> Unit
        }

        // Same-source duplicate: a UPI app notification and the bank SMS often
        // describe the same payment.
        val existing = upiRefId?.let { dao.findByUpiRefId(it) }
            ?: dao.findRecentDuplicate(direction.name, amount, timestamp, DUPLICATE_WINDOW_MS)

        // Two real payments can share an amount seconds apart. Different references
        // prove they are distinct, so never merge those.
        if (existing != null && PaymentMergePolicy.isSameSourceDuplicate(incoming, existing)) {
            val merged = existing.copy(
                upiRefId = existing.upiRefId ?: upiRefId,
                vpa = existing.vpa ?: vpa
            )
            dao.update(merged)
            UpiCaptureListeners.dispatch(merged, isNew = false)
            return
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
        val stored = dao.getById(id) ?: return
        UpiCaptureListeners.dispatch(stored, isNew = true)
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
