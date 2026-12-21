package com.example.upispeaker.navigation

import kotlinx.serialization.Serializable

/** Type-safe destinations of `:app-speaker`. Sheets stay as overlays, not routes. */
@Serializable
data object SpeakerHomeRoute

@Serializable
data object SpeakerHistoryRoute

@Serializable
data class SpeakerAddManualRoute(
    val direction: String,
    val editingTransactionId: Long? = null
)

@Serializable
data object SpeakerSmsImportRoute

@Serializable
data object SpeakerSmsPasteRoute

@Serializable
data class SpeakerStatsRoute(val yearMonth: String? = null)

@Serializable
data class SpeakerTransactionDetailRoute(val transactionId: Long)
