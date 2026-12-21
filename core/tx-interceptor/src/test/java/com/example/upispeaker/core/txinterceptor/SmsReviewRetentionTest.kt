package com.example.upispeaker.core.txinterceptor

import com.example.upispeaker.core.database.SmsReviewRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmsReviewRetentionTest {

    private val day = 24L * 60L * 60L * 1000L
    private val now = 1_800_000_000_000L

    @Test
    fun unresolvedCandidate_expiresAfter180Days() {
        assertFalse(SmsReviewRetention.isExpired(now - 179 * day, now))
        assertFalse(SmsReviewRetention.isExpired(now - 180 * day, now))
        assertTrue(SmsReviewRetention.isExpired(now - 181 * day, now))
    }

    @Test
    fun cutoff_isExactly180DaysBeforeNow() {
        assertEquals(now - 180 * day, SmsReviewRetention.cutoff(now))
    }

    @Test
    fun maxAge_is180Days() {
        assertEquals(180, SmsReviewRetention.MAX_AGE_DAYS)
    }
}
