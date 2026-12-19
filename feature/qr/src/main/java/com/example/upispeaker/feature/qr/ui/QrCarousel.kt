package com.example.upispeaker.feature.qr.ui

import android.content.ClipData
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.upispeaker.feature.qr.QrCardTheme
import com.example.upispeaker.feature.qr.QrCodeGenerator
import com.example.upispeaker.feature.qr.UpiQrPayload
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.qrMatrixInkArgb
import kotlinx.coroutines.launch
import java.util.Locale

private val CardHeight = 348.dp
private val CardShape = RoundedCornerShape(22.dp)
private val QrSize = 180.dp
private val QrFramePadding = 14.dp

// The standee is a printed artifact: it stays white with dark ink in both themes.
private val StandeePaper = Color(0xFFFFFFFF)
private val StandeeInk = Color(0xFF111312)
private val StandeeSecondary = Color(0xFF575B58)
private val StandeeMuted = Color(0xFF8C908D)
private val StandeeHairline = Color(0xFFE6E4DE)

/**
 * Swipeable standees: the primary saved QR first, adjacent QRs peeking at the edges, and
 * an "Add QR" card at the end.
 */
@Composable
fun QrCarousel(
    profiles: List<QrProfileEntity>,
    modifier: Modifier = Modifier,
    amount: String? = null,
    onAddClick: () -> Unit,
    onEditClick: (QrProfileEntity) -> Unit,
    onCurrentProfileChanged: (QrProfileEntity?) -> Unit = {}
) {
    val pageCount = profiles.size + 1
    val pagerState = rememberPagerState(pageCount = { pageCount })

    LaunchedEffect(pagerState.currentPage, profiles) {
        onCurrentProfileChanged(profiles.getOrNull(pagerState.currentPage))
    }

    HorizontalPager(
        state = pagerState,
        contentPadding = PaddingValues(horizontal = 44.dp),
        pageSpacing = 12.dp,
        modifier = modifier.fillMaxWidth()
    ) { page ->
        if (page < profiles.size) {
            QrStandeeCard(
                profile = profiles[page],
                amount = amount,
                onClick = { onEditClick(profiles[page]) }
            )
        } else {
            AddQrCard(onClick = onAddClick)
        }
    }
}

/**
 * A premium physical standee: themed header strip, a framed high-contrast QR and the
 * payee identity underneath.
 */
@Composable
fun QrStandeeCard(
    profile: QrProfileEntity,
    modifier: Modifier = Modifier,
    amount: String? = null,
    onClick: (() -> Unit)? = null
) {
    val theme = QrCardTheme.fromKey(profile.themeKey)
    val payload = UpiQrPayload.build(profile.upiId, profile.payeeName, amount)
    val ink = qrMatrixInkArgb(profile.themeKey, profile.useBlackQrMatrix)
    val bitmap = remember(payload, ink) {
        // H error correction: the center badge and a smudge still scan.
        QrCodeGenerator.generate(payload, 1024, inkColor = ink)
    }
    val clipboard = LocalClipboard.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Surface(
        shape = CardShape,
        color = StandeePaper,
        modifier = modifier
            .fillMaxWidth()
            .height(CardHeight)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Column {
            StandeeHeader(theme = theme, label = profile.label)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                QrFrame(bitmap = bitmap, theme = theme, payeeName = profile.payeeName)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = profile.payeeName,
                    color = StandeeInk,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = profile.upiId,
                        color = StandeeSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = "Copy UPI ID",
                        tint = StandeeMuted,
                        modifier = Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    clipboard.setClipEntry(
                                        ClipEntry(
                                            ClipData.newPlainText("UPI ID", profile.upiId)
                                        )
                                    )
                                }
                                Toast.makeText(context, "UPI ID copied", Toast.LENGTH_SHORT).show()
                            }
                    )
                }
                if (profile.isPrimary) {
                    Spacer(modifier = Modifier.height(6.dp))
                    PrimaryPill(theme = theme)
                }
            }
        }
    }
}

/** Colored header strip carrying the standee label and the UPI wordmark. */
@Composable
private fun StandeeHeader(theme: QrCardTheme, label: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(theme.headerColor)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.9f))
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label.uppercase(Locale.ROOT),
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = "UPI",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
}

/**
 * The scannable part: a generous quiet zone inside a hairline frame, with the module ink
 * matching the card theme. The small center monogram is safe thanks to error correction H.
 */
@Composable
private fun QrFrame(bitmap: Bitmap, theme: QrCardTheme, payeeName: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = StandeePaper,
        border = BorderStroke(0.75.dp, StandeeHairline)
    ) {
        Box(modifier = Modifier.padding(QrFramePadding)) {
            Box(contentAlignment = Alignment.Center) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "UPI QR for $payeeName",
                    modifier = Modifier.size(QrSize)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = StandeePaper
                ) {
                    Box(
                        modifier = Modifier
                            .height(24.dp)
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "UPI",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = theme.headerColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PrimaryPill(theme: QrCardTheme) {
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = theme.accentColor
    ) {
        Text(
            text = "PRIMARY",
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.6.sp,
            color = theme.headerColor,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

@Composable
private fun AddQrCard(onClick: () -> Unit) {
    val outline = MaterialTheme.colorScheme.outline
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(CardHeight)
            .clip(CardShape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .drawWithContent {
                drawContent()
                drawRoundRect(
                    color = outline,
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(
                            floatArrayOf(9.dp.toPx(), 7.dp.toPx())
                        )
                    ),
                    cornerRadius = CornerRadius(22.dp.toPx())
                )
            }
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(10.dp).size(24.dp)
                )
            }
            Text(
                text = "Add QR",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Save another UPI ID",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
