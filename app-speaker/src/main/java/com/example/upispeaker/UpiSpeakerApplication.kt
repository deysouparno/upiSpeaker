package com.example.upispeaker

import android.app.Application
import com.example.upispeaker.core.txinterceptor.UpiCaptureListeners

/**
 * Creates the shared speaker services and registers `:app-speaker`'s reaction to captured
 * payments: speak credits aloud.
 */
class UpiSpeakerApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        SpeakerServices.init(this)
        UpiCaptureListeners.register(SpeakerCaptureListener(this))
    }
}
