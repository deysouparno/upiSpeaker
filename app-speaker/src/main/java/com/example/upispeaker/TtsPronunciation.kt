package com.example.upispeaker

/**
 * Spoken forms for UPI app names, tuned for the en-IN text-to-speech engine.
 *
 * The mapping is applied as a substring replacement so variants keep their suffix:
 * "PhonePe Business" is spoken as "Phone Pay Business".
 */
private val APP_PRONUNCIATIONS = listOf(
    "BharatPe" to "Bharat Pay",
    "PhonePe" to "Phone Pay",
    "Paytm" to "Pay T M"
)

/** Turns a display name into the way it should be spoken aloud. */
fun spokenAppName(appName: String): String =
    APP_PRONUNCIATIONS.fold(appName) { spoken, (written, phonetic) ->
        spoken.replace(written, phonetic, ignoreCase = true)
    }
