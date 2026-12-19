package com.example.upispeaker

import java.time.LocalTime

/**
 * Decides whether a payment may be announced right now.
 *
 * Pure Kotlin on purpose: the same range logic has to be unit-testable without an emulator,
 * and the notification service must still save the transaction while staying silent.
 */
object QuietHoursChecker {

    /**
     * True when [now] falls inside the configured quiet window.
     *
     * The window is half-open: it includes the start minute and excludes the end minute.
     * Overnight ranges (`22:00 → 07:00`) wrap around midnight and match either side of it;
     * same-day ranges (`13:00 → 15:00`) match between the two. An empty range
     * (start == end) is treated as "no quiet hours" instead of "all day".
     */
    fun isInQuietHours(now: LocalTime, settings: SpeakerSettings): Boolean {
        if (!settings.quietHoursEnabled) return false

        val start = LocalTime.of(
            settings.quietHoursStartHour.coerceIn(0, 23),
            settings.quietHoursStartMinute.coerceIn(0, 59)
        )
        val end = LocalTime.of(
            settings.quietHoursEndHour.coerceIn(0, 23),
            settings.quietHoursEndMinute.coerceIn(0, 59)
        )
        if (start == end) return false

        return if (start < end) {
            now >= start && now < end
        } else {
            now >= start || now < end
        }
    }
}
