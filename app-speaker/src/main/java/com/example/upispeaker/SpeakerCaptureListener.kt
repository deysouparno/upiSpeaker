package com.example.upispeaker

import android.content.Context
import com.example.upispeaker.core.database.AppDatabase
import com.example.upispeaker.core.database.CategorizationStatus
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.txinterceptor.UpiCaptureListener

/**
 * `:app-speaker`'s half of the capture pipeline.
 *
 * Incoming credits are announced through [PaymentAudioAnnouncer] (volume boost, routing,
 * chime, then TTS), and every captured row is marked complete because this app deliberately
 * runs no categorizer (that is `:app-expense`'s job).
 */
class SpeakerCaptureListener(context: Context) : UpiCaptureListener {

    private val appContext = context.applicationContext

    override suspend fun onUpiTransactionCaptured(transaction: UpiTransaction, isNew: Boolean) {
        if (!isNew) return

        // No AI in this app: the row is final as soon as it is captured.
        AppDatabase.getDatabase(appContext).transactionDao().update(
            transaction.copy(
                categorizationStatus = CategorizationStatus.AI_DONE.name,
                aiEngineUsed = UpiTransaction.AI_ENGINE_SPEAKER
            )
        )

        if (transaction.direction == TransactionDirection.CREDIT.name) {
            val spokenAmount = transaction.amount.toDoubleOrNull()?.toLong()?.toString()
                ?: transaction.amount
            SpeakerServices.announcer.announce(
                "Rupees $spokenAmount received on ${spokenAppName(transaction.appName)}"
            )
        }
    }
}
