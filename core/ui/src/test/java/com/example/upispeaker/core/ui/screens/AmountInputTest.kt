package com.example.upispeaker.core.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class AmountInputTest {

    @Test
    fun leadingZeroIsDroppedWhileTyping() {
        assertEquals("5", normalizeAmountInput("05"))
        assertEquals("12", normalizeAmountInput("0012"))
    }

    @Test
    fun decimalKeepsASingleLeadingZero() {
        assertEquals("0.5", normalizeAmountInput("0.5"))
        assertEquals("0.", normalizeAmountInput("0."))
        assertEquals("0.50", normalizeAmountInput("00.50"))
    }

    @Test
    fun onlyOneDotAndTwoDecimals() {
        assertEquals("10.25", normalizeAmountInput("10.259"))
        assertEquals("10.25", normalizeAmountInput("10.2.5"))
        // A trailing dot is kept so the user can keep typing decimals.
        assertEquals("7.", normalizeAmountInput("7."))
    }

    @Test
    fun nonNumericCharactersAreDropped() {
        assertEquals("500", normalizeAmountInput("₹5a0b0"))
        assertEquals("", normalizeAmountInput("abc"))
        assertEquals("", normalizeAmountInput(""))
    }

    @Test
    fun zeroAloneIsKept() {
        assertEquals("0", normalizeAmountInput("0"))
        assertEquals("0", normalizeAmountInput("000"))
    }
}
