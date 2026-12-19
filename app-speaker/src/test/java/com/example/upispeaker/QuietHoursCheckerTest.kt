package com.example.upispeaker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class QuietHoursCheckerTest {

    private val overnight = SpeakerSettings(
        quietHoursEnabled = true,
        quietHoursStartHour = 22,
        quietHoursStartMinute = 0,
        quietHoursEndHour = 7,
        quietHoursEndMinute = 0
    )

    private val sameDay = SpeakerSettings(
        quietHoursEnabled = true,
        quietHoursStartHour = 13,
        quietHoursStartMinute = 0,
        quietHoursEndHour = 15,
        quietHoursEndMinute = 0
    )

    @Test
    fun overnightRange_matchesBothSidesOfMidnight() {
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(23, 0), overnight))
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(2, 30), overnight))
        assertFalse(QuietHoursChecker.isInQuietHours(LocalTime.of(12, 0), overnight))
    }

    @Test
    fun boundaries_areStartInclusiveEndExclusive() {
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(22, 0), overnight))
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(22, 1), overnight))
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(6, 59), overnight))
        assertFalse(QuietHoursChecker.isInQuietHours(LocalTime.of(7, 0), overnight))
    }

    @Test
    fun sameDayRange_matchesOnlyInBetween() {
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(13, 0), sameDay))
        assertTrue(QuietHoursChecker.isInQuietHours(LocalTime.of(14, 59), sameDay))
        assertFalse(QuietHoursChecker.isInQuietHours(LocalTime.of(12, 59), sameDay))
        assertFalse(QuietHoursChecker.isInQuietHours(LocalTime.of(15, 0), sameDay))
    }

    @Test
    fun disabled_neverMatches() {
        assertFalse(
            QuietHoursChecker.isInQuietHours(
                LocalTime.of(23, 0),
                overnight.copy(quietHoursEnabled = false)
            )
        )
    }

    @Test
    fun emptyRange_isTreatedAsNoQuietHours() {
        assertFalse(
            QuietHoursChecker.isInQuietHours(
                LocalTime.of(23, 0),
                overnight.copy(quietHoursEndHour = 22, quietHoursEndMinute = 0)
            )
        )
    }
}
