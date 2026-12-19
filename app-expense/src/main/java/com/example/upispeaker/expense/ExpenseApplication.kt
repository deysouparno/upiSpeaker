package com.example.upispeaker.expense

import android.app.Application
import com.example.upispeaker.core.txinterceptor.UpiCaptureListeners

/**
 * Registers `:app-expense`'s reaction to captured payments: enrich each new row with the
 * learned merchant graph / keyword fallback and queue it for Gemini Nano.
 */
class ExpenseApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        UpiCaptureListeners.register(ExpenseCaptureListener(this))
    }
}
