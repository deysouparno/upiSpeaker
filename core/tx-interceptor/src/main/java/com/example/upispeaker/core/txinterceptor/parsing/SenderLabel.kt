package com.example.upispeaker.core.txinterceptor.parsing

/**
 * Turns a bank sender ID into a readable label: "AD-SSFBNK-T" -> "SSFBNK",
 * "VK-HDFCBK-S" -> "HDFCBK". The SMS notification path and the import screens
 * both use this so a bank looks the same however the row was captured.
 */
fun senderLabel(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return "SMS"
    // Plain addresses (phone numbers, saved contact names) are already readable.
    if ('-' !in trimmed) return trimmed
    val tokens = trimmed.split('-', ' ', ':').map { it.trim() }.filter { it.isNotEmpty() }
    return tokens.maxByOrNull { it.length } ?: trimmed
}
