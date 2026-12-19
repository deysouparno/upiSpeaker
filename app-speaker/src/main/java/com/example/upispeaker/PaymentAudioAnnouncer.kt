package com.example.upispeaker

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalTime
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Serializes audio work.
 *
 * Back-to-back payments must never overlap, and - more importantly - the second
 * announcement must not save the boosted volume as its "original". Waiting for the first
 * to restore makes every announcement see the user's real volume.
 */
internal class AnnouncementQueue {
    private val mutex = Mutex()

    suspend fun run(block: suspend () -> Unit) = mutex.withLock { block() }
}

/**
 * The single audio path for payment announcements: chime, TTS, audio focus, routing and
 * volume boost with guaranteed restore.
 *
 * The announcement runs to completion (or an 8 s timeout) inside [AnnouncementQueue], and
 * everything that was changed is put back in a `finally` block.
 */
class PaymentAudioAnnouncer(
    context: Context,
    private val preferences: SpeakerPreferences
) : TextToSpeech.OnInitListener {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val queue = AnnouncementQueue()
    private val ttsReady = CompletableDeferred<Boolean>()
    private val tts = TextToSpeech(appContext, this)

    @Volatile
    private var ttsInitialized = false

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val language = tts.setLanguage(Locale("en", "IN"))
            ttsInitialized = language != TextToSpeech.LANG_MISSING_DATA &&
                language != TextToSpeech.LANG_NOT_SUPPORTED
            if (ttsInitialized) {
                tts.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
            } else {
                Log.e("PaymentAudioAnnouncer", "TTS language not supported")
            }
        }
        ttsReady.complete(ttsInitialized)
    }

    /**
     * Announces one payment, or previews the alert with [isTest] = true (bypasses quiet
     * hours and silent mode).
     *
     * [settingsOverride] lets the settings sheet preview unsaved changes without writing
     * them to disk first.
     */
    suspend fun announce(
        message: String,
        isTest: Boolean = false,
        settingsOverride: SpeakerSettings? = null
    ) {
        val settings = settingsOverride ?: preferences.settings.first()

        // Muted: no chime, no voice. The caller has already stored the transaction.
        if (settings.alertMode == AlertMode.MUTED) return
        // Polite on a personal phone: stay silent on Silent/Vibrate unless previewing.
        if (!isTest && settings.respectSilentAndVibrate &&
            audioManager.ringerMode != AudioManager.RINGER_MODE_NORMAL
        ) {
            return
        }
        if (!isTest && QuietHoursChecker.isInQuietHours(LocalTime.now(), settings)) return

        queue.run {
            // STREAM_MUSIC is what a Bluetooth speaker or the phone's media route plays on.
            val stream = AudioManager.STREAM_MUSIC
            // Volume override is opt-in: when off, nothing on the device is modified.
            val overrideVolume = settings.overrideDeviceVolume
            val originalVolume = if (overrideVolume) {
                runCatching { audioManager.getStreamVolume(stream) }.getOrDefault(-1)
            } else {
                -1
            }
            val maxVolume = if (overrideVolume) {
                runCatching { audioManager.getStreamMaxVolume(stream) }.getOrDefault(0)
            } else {
                0
            }
            val focusRequest = requestFocus()
            var communicationDeviceSet = false
            var volumeBoosted = false

            try {
                communicationDeviceSet = applyRoute(settings.audioRouteMode)

                if (overrideVolume && originalVolume >= 0 && maxVolume > 0) {
                    val target =
                        (maxVolume * settings.clampedVolumePercent / 100f).roundToInt()
                    // Never lower a speaker the user already turned up.
                    if (originalVolume < target) {
                        runCatching { audioManager.setStreamVolume(stream, target, 0) }
                            .onSuccess { volumeBoosted = true }
                    }
                }

                when (settings.alertMode) {
                    AlertMode.CHIME_ONLY -> SoundboxChime.playChime()

                    AlertMode.VOICE -> {
                        if (settings.playChimeBeforeVoice) {
                            SoundboxChime.playChime()
                            delay(CHIME_SETTLE_MS)
                        }
                        speakAndAwait(message)
                    }

                    // Guarded above; kept so the mode set stays exhaustive.
                    AlertMode.MUTED -> Unit
                }
            } finally {
                if (volumeBoosted && originalVolume >= 0) {
                    runCatching { audioManager.setStreamVolume(stream, originalVolume, 0) }
                }
                if (communicationDeviceSet) {
                    runCatching { audioManager.clearCommunicationDevice() }
                }
                focusRequest?.let { runCatching { audioManager.abandonAudioFocusRequest(it) } }
            }
        }
    }

    private fun requestFocus(): AudioFocusRequest? {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(attributes)
            .build()
        val granted = runCatching { audioManager.requestAudioFocus(request) }
            .getOrDefault(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        return if (granted == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) request else null
    }

    /** @return true when a communication device was forced and must be cleared afterwards. */
    private fun applyRoute(mode: AudioRouteMode): Boolean {
        val devices = runCatching { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            .getOrDefault(emptyArray())

        return when (mode) {
            AudioRouteMode.AUTO -> false

            AudioRouteMode.FORCE_SPEAKER -> {
                val speaker = devices.firstOrNull {
                    it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                } ?: return false
                runCatching { audioManager.setCommunicationDevice(speaker) }.isSuccess
            }

            AudioRouteMode.BLUETOOTH_PREFERRED -> {
                val bluetooth = devices.firstOrNull { it.type in BLUETOOTH_TYPES }
                if (bluetooth != null) {
                    // The media route already follows the connected Bluetooth device; the
                    // point of this mode is to *not* force the phone speaker.
                    false
                } else {
                    val speaker = devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    } ?: return false
                    runCatching { audioManager.setCommunicationDevice(speaker) }.isSuccess
                }
            }
        }
    }

    private suspend fun speakAndAwait(message: String) {
        val ready = withTimeoutOrNull(TTS_INIT_TIMEOUT_MS) { ttsReady.await() } ?: false
        if (!ready) return

        val expectedUtteranceId = "payment-${System.nanoTime()}"
        val done = CompletableDeferred<Unit>()
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit

            override fun onDone(utteranceId: String?) {
                if (utteranceId == expectedUtteranceId) done.complete(Unit)
            }

            @Deprecated("Deprecated by the platform")
            override fun onError(utteranceId: String?) {
                done.complete(Unit)
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                done.complete(Unit)
            }
        })
        tts.speak(message, TextToSpeech.QUEUE_FLUSH, null, expectedUtteranceId)
        // Safety net: a broken TTS must still release focus and restore the volume.
        withTimeoutOrNull(TTS_SPEAK_TIMEOUT_MS) { done.await() }
    }

    private companion object {
        const val CHIME_SETTLE_MS = 420L
        const val TTS_INIT_TIMEOUT_MS = 3_000L
        const val TTS_SPEAK_TIMEOUT_MS = 8_000L
        val BLUETOOTH_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        )
    }
}
