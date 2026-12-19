package com.example.upispeaker

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the speaker does for a payment alert. Long-pressing the status pill flips to MUTED. */
enum class AlertMode(val label: String) {
    VOICE("Voice"),
    CHIME_ONLY("Chime Only"),
    MUTED("Muted")
}

enum class AudioRouteMode(val label: String) {
    AUTO("Auto"),
    FORCE_SPEAKER("Speaker"),
    BLUETOOTH_PREFERRED("Bluetooth")
}

/**
 * Everything the soundbox behaviour is configured by.
 *
 * Polite defaults for a personal phone: the device volume is never touched unless the user
 * opts in, and alerts stay silent on Vibrate/Silent.
 */
data class SpeakerSettings(
    val alertMode: AlertMode = AlertMode.VOICE,
    /** Opt-in: only then is the stream volume raised and restored around an alert. */
    val overrideDeviceVolume: Boolean = false,
    val targetAlertVolumePercent: Int = 85,
    /** Skip audio while the phone is on Vibrate/Silent (test alerts bypass it). */
    val respectSilentAndVibrate: Boolean = true,
    val playChimeBeforeVoice: Boolean = true,
    val audioRouteMode: AudioRouteMode = AudioRouteMode.AUTO,
    val quietHoursEnabled: Boolean = false,
    val quietHoursStartHour: Int = 22,
    val quietHoursStartMinute: Int = 0,
    val quietHoursEndHour: Int = 7,
    val quietHoursEndMinute: Int = 0
) {
    /** Clamped to the supported slider range so a bad stored value can never mute the alert. */
    val clampedVolumePercent: Int
        get() = targetAlertVolumePercent.coerceIn(MIN_ALERT_VOLUME_PERCENT, MAX_ALERT_VOLUME_PERCENT)

    companion object {
        const val MIN_ALERT_VOLUME_PERCENT = 30
        const val MAX_ALERT_VOLUME_PERCENT = 100
    }
}

/**
 * Local-only preference store.
 *
 * SharedPreferences keeps the app dependency-free and fully offline; every write is also
 * mirrored into a [StateFlow] so the audio sheet and the announcer always read the same
 * value without a disk round-trip.
 */
class SpeakerPreferences(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    private val state = MutableStateFlow(prefs.readSettings())

    val settings: StateFlow<SpeakerSettings> = state.asStateFlow()

    // Kept in a field: a registered listener must not be garbage-collected.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        state.value = prefs.readSettings()
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun update(transform: (SpeakerSettings) -> SpeakerSettings) {
        val next = transform(state.value)
        prefs.edit()
            .putString(KEY_ALERT_MODE, next.alertMode.name)
            .putBoolean(KEY_OVERRIDE_VOLUME, next.overrideDeviceVolume)
            .putInt(KEY_VOLUME_PERCENT, next.targetAlertVolumePercent)
            .putBoolean(KEY_RESPECT_SILENT, next.respectSilentAndVibrate)
            .putBoolean(KEY_CHIME, next.playChimeBeforeVoice)
            .putString(KEY_ROUTE, next.audioRouteMode.name)
            .putBoolean(KEY_QUIET_ENABLED, next.quietHoursEnabled)
            .putInt(KEY_QUIET_START_HOUR, next.quietHoursStartHour)
            .putInt(KEY_QUIET_START_MINUTE, next.quietHoursStartMinute)
            .putInt(KEY_QUIET_END_HOUR, next.quietHoursEndHour)
            .putInt(KEY_QUIET_END_MINUTE, next.quietHoursEndMinute)
            .apply()
        state.value = next
    }

    fun setAlertMode(value: AlertMode) = update { it.copy(alertMode = value) }

    fun setOverrideDeviceVolume(value: Boolean) = update { it.copy(overrideDeviceVolume = value) }

    fun setTargetAlertVolumePercent(value: Int) =
        update { it.copy(targetAlertVolumePercent = value) }

    fun setRespectSilentAndVibrate(value: Boolean) =
        update { it.copy(respectSilentAndVibrate = value) }

    fun setPlayChimeBeforeVoice(value: Boolean) = update { it.copy(playChimeBeforeVoice = value) }

    fun setAudioRouteMode(value: AudioRouteMode) = update { it.copy(audioRouteMode = value) }

    fun setQuietHoursEnabled(value: Boolean) = update { it.copy(quietHoursEnabled = value) }

    fun setQuietHoursStart(hour: Int, minute: Int) =
        update { it.copy(quietHoursStartHour = hour, quietHoursStartMinute = minute) }

    fun setQuietHoursEnd(hour: Int, minute: Int) =
        update { it.copy(quietHoursEndHour = hour, quietHoursEndMinute = minute) }

    private fun SharedPreferences.readSettings(): SpeakerSettings = SpeakerSettings(
        alertMode = getString(KEY_ALERT_MODE, null)
            ?.let { name -> AlertMode.entries.firstOrNull { it.name == name } }
            ?: AlertMode.VOICE,
        overrideDeviceVolume = getBoolean(KEY_OVERRIDE_VOLUME, false),
        targetAlertVolumePercent = getInt(KEY_VOLUME_PERCENT, 85),
        respectSilentAndVibrate = getBoolean(KEY_RESPECT_SILENT, true),
        playChimeBeforeVoice = getBoolean(KEY_CHIME, true),
        audioRouteMode = getString(KEY_ROUTE, null)
            ?.let { name -> AudioRouteMode.entries.firstOrNull { it.name == name } }
            ?: AudioRouteMode.AUTO,
        quietHoursEnabled = getBoolean(KEY_QUIET_ENABLED, false),
        quietHoursStartHour = getInt(KEY_QUIET_START_HOUR, 22),
        quietHoursStartMinute = getInt(KEY_QUIET_START_MINUTE, 0),
        quietHoursEndHour = getInt(KEY_QUIET_END_HOUR, 7),
        quietHoursEndMinute = getInt(KEY_QUIET_END_MINUTE, 0)
    )

    private companion object {
        const val FILE_NAME = "speaker_settings"
        const val KEY_ALERT_MODE = "alert_mode"
        const val KEY_OVERRIDE_VOLUME = "override_device_volume"
        const val KEY_VOLUME_PERCENT = "target_alert_volume_percent"
        const val KEY_RESPECT_SILENT = "respect_silent_and_vibrate"
        const val KEY_CHIME = "play_chime_before_voice"
        const val KEY_ROUTE = "audio_route_mode"
        const val KEY_QUIET_ENABLED = "quiet_hours_enabled"
        const val KEY_QUIET_START_HOUR = "quiet_hours_start_hour"
        const val KEY_QUIET_START_MINUTE = "quiet_hours_start_minute"
        const val KEY_QUIET_END_HOUR = "quiet_hours_end_hour"
        const val KEY_QUIET_END_MINUTE = "quiet_hours_end_minute"
    }
}
