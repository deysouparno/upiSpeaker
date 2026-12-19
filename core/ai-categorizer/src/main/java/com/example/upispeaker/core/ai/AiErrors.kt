package com.example.upispeaker.core.ai

import com.google.mlkit.genai.common.GenAiException

/**
 * Failure policy for the AI path: one function to describe a failure for the inspector and
 * one to decide whether it is worth retrying later.
 */

internal fun describeAiError(error: Throwable): String {
    val parts = mutableListOf<String>()
    var current: Throwable? = error
    var depth = 0
    while (current != null && depth < 4) {
        val label = current::class.java.simpleName
        val message = current.message
        parts += if (message.isNullOrBlank()) label else "$label: $message"
        if (current is GenAiException) {
            parts += "errorCode=${current.errorCode} " +
                "aiCoreErrorCode=${current.aiCoreErrorCode} " +
                "aiCoreErrorType=${current.aiCoreErrorType}"
        }
        current = current.cause
        depth++
    }
    return parts.joinToString(" | ")
}

/**
 * Errors that only mean "try again when the app is in the foreground / the model is ready".
 * Everything else is a real failure and is surfaced in the inspector.
 */
internal fun isRetryableAiError(error: String): Boolean =
    error.contains("background", ignoreCase = true) ||
        error.contains("not_available", ignoreCase = true) ||
        Regex("""\berrorCode=8\b""").containsMatchIn(error)
