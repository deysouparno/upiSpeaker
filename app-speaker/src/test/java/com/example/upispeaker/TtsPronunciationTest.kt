package com.example.upispeaker

import org.junit.Assert.assertEquals
import org.junit.Test

class TtsPronunciationTest {

    @Test
    fun paytmIsSpelledOut() {
        assertEquals("Pay T M", spokenAppName("Paytm"))
        assertEquals("Pay T M Business", spokenAppName("Paytm Business"))
    }

    @Test
    fun phonePeIsSpokenAsPhonePay() {
        assertEquals("Phone Pay", spokenAppName("PhonePe"))
        assertEquals("Phone Pay Business", spokenAppName("PhonePe Business"))
    }

    @Test
    fun bharatPeIsSpokenAsBharatPay() {
        assertEquals("Bharat Pay", spokenAppName("BharatPe"))
    }

    @Test
    fun otherNamesAreKept() {
        assertEquals("Google Pay", spokenAppName("Google Pay"))
        assertEquals("HDFCBK", spokenAppName("HDFCBK"))
        assertEquals("", spokenAppName(""))
    }
}
