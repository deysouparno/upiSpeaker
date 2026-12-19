package com.example.upispeaker.feature.qr.ui

import android.view.WindowManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.example.upispeaker.feature.qr.QrCardTheme
import com.example.upispeaker.feature.qr.QrCodeGenerator
import com.example.upispeaker.feature.qr.UpiQrPayload
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.qrMatrixInkArgb

/**
 * Full-screen standee for a customer to scan.
 *
 * The window brightness is boosted to `1.0f` while the dialog is visible and restored to
 * the previous value on dismiss, so scanning works in dim shops without touching the
 * device's system setting.
 */
@Composable
fun QrFullScreenDialog(
    profile: QrProfileEntity,
    amount: String? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        val view = LocalView.current
        val context = LocalContext.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val previous = window?.attributes?.screenBrightness
                ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = 1.0f }
            }
            onDispose {
                window?.let { w ->
                    w.attributes = w.attributes.apply { screenBrightness = previous }
                }
            }
        }

        val payload = UpiQrPayload.build(profile.upiId, profile.payeeName, amount)
        val theme = QrCardTheme.fromKey(profile.themeKey)
        val ink = qrMatrixInkArgb(profile.themeKey, profile.useBlackQrMatrix)
        val bitmap = remember(payload, ink) {
            QrCodeGenerator.generate(payload, 1024, inkColor = ink)
        }

        Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
            Box(modifier = Modifier.fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = profile.payeeName,
                        color = Color(0xFF111312),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = profile.upiId,
                        color = Color(0xFF575B58),
                        fontSize = 14.sp
                    )
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "UPI QR for ${profile.payeeName}",
                        modifier = Modifier.size(300.dp)
                    )
                    if (amount != null) {
                        Text(
                            text = "₹$amount",
                            color = theme.headerColor,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Scan & Pay with any UPI app",
                        color = Color(0xFF8C908D),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                ) {
                    IconButton(
                        onClick = {
                            QrPosterSharer.share(
                                context,
                                profile,
                                amount,
                                QrPosterSharer.Style.PAYMENT_QR
                            )
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share QR",
                            tint = Color(0xFF575B58)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF575B58)
                        )
                    }
                }
            }
        }
    }
}
