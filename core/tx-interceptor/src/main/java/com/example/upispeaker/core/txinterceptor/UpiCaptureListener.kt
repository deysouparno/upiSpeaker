package com.example.upispeaker.core.txinterceptor

import com.example.upispeaker.core.database.UpiTransaction
import java.util.concurrent.CopyOnWriteArrayList

/**
 * App-specific reaction to a captured payment.
 *
 * `:core:tx-interceptor` only parses and stores payments. Each app decides what a payment
 * means for it (`:app-speaker` speaks credits, `:app-expense` queues debits for the AI
 * categorizer) by registering a listener at startup.
 */
interface UpiCaptureListener {
    /** Called off the main thread after the payment row is stored. */
    suspend fun onUpiTransactionCaptured(transaction: UpiTransaction, isNew: Boolean)
}

/** Process-wide registry filled by each app's `Application.onCreate`. */
object UpiCaptureListeners {
    private val listeners = CopyOnWriteArrayList<UpiCaptureListener>()

    fun register(listener: UpiCaptureListener) {
        listeners += listener
    }

    fun unregister(listener: UpiCaptureListener) {
        listeners -= listener
    }

    suspend fun dispatch(transaction: UpiTransaction, isNew: Boolean) {
        listeners.forEach { it.onUpiTransactionCaptured(transaction, isNew) }
    }
}
