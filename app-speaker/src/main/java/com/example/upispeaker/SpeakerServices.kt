package com.example.upispeaker

import android.content.Context

/**
 * Process-wide holder for app-scoped speaker services, created once in
 * [UpiSpeakerApplication.onCreate].
 *
 * The notification listener and the settings sheet must share one announcer, otherwise two
 * Mutex instances would let announcements overlap and restore the wrong volume.
 */
object SpeakerServices {

    @Volatile
    private var preferencesRef: SpeakerPreferences? = null

    @Volatile
    private var announcerRef: PaymentAudioAnnouncer? = null

    val preferences: SpeakerPreferences
        get() = checkNotNull(preferencesRef) { "SpeakerServices.init() was not called" }

    val announcer: PaymentAudioAnnouncer
        get() = checkNotNull(announcerRef) { "SpeakerServices.init() was not called" }

    fun init(context: Context) {
        if (preferencesRef != null) return
        synchronized(this) {
            if (preferencesRef != null) return
            val preferences = SpeakerPreferences(context)
            preferencesRef = preferences
            announcerRef = PaymentAudioAnnouncer(context, preferences)
        }
    }
}
