package com.example.upispeaker

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.upispeaker.data.AppDatabase
import com.example.upispeaker.data.UpiTransaction
import com.example.upispeaker.ui.theme.UpiSpeakerTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch

@Composable
fun MainScreen(modifier: Modifier = Modifier, vm: TransactionViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val transactions by vm.transactions.collectAsStateWithLifecycle()
    var hasPermission by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hasPermission = isNotificationListenerEnabled(context)
        }
    }

    val testApps = listOf("Paytm", "PhonePe", "Google Pay", "Amazon Pay", "CRED", "BharatPe", "BHIM UPI", "Navi")

    Box(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            if (!hasPermission) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color(0xFF1565C0)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Notification access required", fontWeight = FontWeight.Bold, color = Color.White)
                        Text("Grant notification listener permission to detect UPI payments.", color = Color.White)
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF42A5F5))
                        ) { Text("Grant Permission", color = Color.White) }
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Text("Transactions", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))

            if (transactions.isEmpty()) {
                Column(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("📭", style = MaterialTheme.typography.displayLarge)
                    Spacer(Modifier.height(8.dp))
                    Text("No transactions yet", style = MaterialTheme.typography.titleMedium)
                    Text("UPI payments will appear here", style = MaterialTheme.typography.bodySmall)
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(transactions, key = { it.id }) { txn ->
                        PaymentTransactionItem(transaction = txn, onReplay = {})
                    }
                }
            }
        }

        Column(
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FloatingActionButton(onClick = {
                MainScope().launch {
                    AppDatabase.getDatabase(context).transactionDao().clearAll()
                }
            }) { Text("Clear") }
            FloatingActionButton(onClick = {
                val app = testApps.random()
                val amt = (1..9999).random()
                val speakName = if (app.equals("Paytm", ignoreCase = true)) "Pay T M" else app
                lateinit var ttsRef: android.speech.tts.TextToSpeech
                val tts = android.speech.tts.TextToSpeech(context) { status ->
                    if (status == android.speech.tts.TextToSpeech.SUCCESS) {
                        ttsRef.language = java.util.Locale("en", "IN")
                        ttsRef.speak("Rupees $amt received on $speakName", android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, null)
                    }
                }
                ttsRef = tts
                MainScope().launch {
                    val dao = AppDatabase.getDatabase(context).transactionDao()
                    val msg = "Test notification $app $amt"
                    if (dao.countByMessage(msg) == 0) {
                        dao.insert(UpiTransaction(appName = app, amount = amt.toString(), rawMessage = msg))
                    }
                }
            }) { Text("Test") }
        }
    }
}

fun isNotificationListenerEnabled(context: Context): Boolean {
    val flat = android.provider.Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners")
    val componentName = ComponentName(context, UpiNotificationService::class.java)
    return flat?.contains(componentName.flattenToString()) == true
}