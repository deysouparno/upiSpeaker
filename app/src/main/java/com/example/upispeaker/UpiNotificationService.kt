package com.example.upispeaker

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.speech.tts.TextToSpeech
import android.util.Log
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.UpiTransaction
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.util.Locale

class UpiNotificationService : NotificationListenerService(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var isTtsInitialized = false
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val targetApps = mapOf(
        "net.one97.paytm" to "Paytm",
        "net.one97.paytm.business" to "Paytm Business",
        "com.phonepe.app" to "PhonePe",
        "com.phonepe.app.business" to "PhonePe Business",
        "com.google.android.apps.nbu.paisa.user" to "Google Pay",
        "com.google.android.apps.nbu.paisa.merchant" to "Google Pay Business"
    )

    override fun onCreate() {
        super.onCreate()
        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            val result = tts.setLanguage(Locale("en", "IN"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.e("TTS", "Language not supported")
            } else {
                isTtsInitialized = true
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val packageName = sbn.packageName
        android.util.Log.d("UpiNotificationService", "onNotificationPosted pkg=$packageName")
        if (targetApps.containsKey(packageName)) {
            val extras = sbn.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString() ?: ""
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString() ?: ""
            val infoText = extras.getCharSequence(Notification.EXTRA_INFO_TEXT)?.toString() ?: ""

            val fullMessage = "$title $text $bigText $subText $infoText"
            android.util.Log.d("UpiNotificationService", "pkg=$packageName msg=$fullMessage")

            if (fullMessage.contains("received", ignoreCase = true) ||
                fullMessage.contains("credited", ignoreCase = true) ||
                fullMessage.contains("deposited", ignoreCase = true)) {

                val amount = extractAmount(fullMessage)
                val appName = targetApps[packageName] ?: packageName

                if (amount != null) {
                    if (isTtsInitialized) {
                        val speakName = if (appName.contains("Paytm", ignoreCase = true)) "Pay T M" else appName
                        val speechText = "Rupees $amount received on $speakName"
                        tts.speak(speechText, TextToSpeech.QUEUE_ADD, null, null)
                    }

                    serviceScope.launch {
                        val dao = AppDatabase.getDatabase(applicationContext).transactionDao()
                        if (dao.countByMessage(fullMessage) == 0) {
                            dao.insert(
                                UpiTransaction(
                                    appName = appName,
                                    amount = amount,
                                    rawMessage = fullMessage
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    private fun extractAmount(message: String): String? {
        val regex = Regex("(?i)(?:Rs\\.?|INR|₹)\\s*([0-9,.]+)")
        val matchResult = regex.find(message)
        return matchResult?.groupValues?.get(1)
    }

    override fun onDestroy() {
        if (this::tts.isInitialized) {
            tts.stop()
            tts.shutdown()
        }
        super.onDestroy()
    }
}