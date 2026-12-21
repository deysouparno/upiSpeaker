package com.example.upispeaker.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyRupee
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Inbox
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.upispeaker.AlertMode
import com.example.upispeaker.SpeakerServices
import com.example.upispeaker.core.database.TransactionDirection
import com.example.upispeaker.core.database.SmsReviewEntity
import com.example.upispeaker.core.database.UpiTransaction
import com.example.upispeaker.core.database.localDate
import com.example.upispeaker.core.txinterceptor.service.isNotificationListenerEnabled
import com.example.upispeaker.core.ui.amountValue
import com.example.upispeaker.core.ui.components.PaymentTransactionItem
import com.example.upispeaker.core.ui.formatCurrency
import com.example.upispeaker.core.ui.theme.CardOverlineStyle
import com.example.upispeaker.core.ui.theme.LocalExtendedColors
import com.example.upispeaker.core.ui.theme.tabularFigures
import com.example.upispeaker.feature.qr.data.QrProfileEntity
import com.example.upispeaker.feature.qr.ui.QrCarousel
import com.example.upispeaker.feature.qr.ui.QrFullScreenDialog
import com.example.upispeaker.feature.qr.ui.QrRequestSheet
import com.example.upispeaker.feature.qr.ui.QrPosterSharer
import com.example.upispeaker.ui.components.SmsReviewSection
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * QR-first home for `:app-speaker`.
 *
 * The QR carousel is the hero and collapses away as the ledger scrolls, leaving a pinned
 * "Today's Collection" strip. Everything below the header is one flat payment ledger.
 */
@Composable
fun HomeScreen(
    transactions: List<UpiTransaction>,
    qrProfiles: List<QrProfileEntity>,
    snackbarHostState: SnackbarHostState,
    onAddQr: () -> Unit,
    onEditQr: (QrProfileEntity) -> Unit,
    onViewAll: () -> Unit,
    onOpenStats: () -> Unit = {},
    onTransactionClick: (UpiTransaction) -> Unit = {},
    reviewCandidates: List<SmsReviewEntity> = emptyList(),
    onConfirmReview: (SmsReviewEntity) -> Unit = {},
    onDismissReview: (SmsReviewEntity) -> Unit = {},
    onOpenReview: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val settings by SpeakerServices.preferences.settings.collectAsStateWithLifecycle()
    var hasNotificationAccess by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            hasNotificationAccess = isNotificationListenerEnabled(context)
        }
    }
    val snackbarHostState = remember { SnackbarHostState() }
    // Remembered so a long-press un-mute returns to the mode the user actually had.
    var lastActiveMode by rememberSaveable { mutableStateOf(AlertMode.VOICE) }
    LaunchedEffect(settings.alertMode) {
        if (settings.alertMode != AlertMode.MUTED) lastActiveMode = settings.alertMode
    }

    var currentProfile by remember { mutableStateOf<QrProfileEntity?>(null) }
    var temporaryAmount by rememberSaveable { mutableStateOf<String?>(null) }
    var fullScreenProfile by remember { mutableStateOf<QrProfileEntity?>(null) }
    var requestSheetOpen by remember { mutableStateOf(false) }
    var audioSheetOpen by remember { mutableStateOf(false) }

    val todayTransactions = transactions.filter { it.localDate() == LocalDate.now() }
    val todayCredit = todayTransactions
        .filter { it.direction == TransactionDirection.CREDIT.name }
        .sumOf { it.amountValue() }

    // The home feed is a received-payments feed; spends live in History.
    val receivedTransactions = transactions.filter {
        it.direction == TransactionDirection.CREDIT.name
    }
    val todayReceivedCount = todayTransactions.count {
        it.direction == TransactionDirection.CREDIT.name
    }

    // 0 = header fully expanded, 1 = fully collapsed. Driven directly by the scroll.
    val collapseFraction by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) {
                1f
            } else {
                (listState.firstVisibleItemScrollOffset / 320f).coerceIn(0f, 1f)
            }
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        HomeTopBar(
            alertMode = settings.alertMode,
            onSpeakerClick = { audioSheetOpen = true },
            onSpeakerLongClick = {
                val next = if (settings.alertMode == AlertMode.MUTED) {
                    lastActiveMode
                } else {
                    AlertMode.MUTED
                }
                SpeakerServices.preferences.setAlertMode(next)
                scope.launch {
                    snackbarHostState.showSnackbar(
                        when (next) {
                            AlertMode.MUTED -> "Speaker muted"
                            AlertMode.CHIME_ONLY -> "Chime alerts active"
                            AlertMode.VOICE -> "Voice alerts active"
                        }
                    )
                }
            }
        )
        Box(modifier = Modifier.weight(1f)) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 96.dp)
            ) {
                item(key = "header") {
                    Column(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = 1f - collapseFraction * 0.35f
                                translationY = -collapseFraction * 16.dp.toPx()
                            },
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        QrCarousel(
                            profiles = qrProfiles,
                            amount = temporaryAmount,
                            onAddClick = onAddQr,
                            onEditClick = onEditQr,
                            onCurrentProfileChanged = { currentProfile = it },
                            modifier = Modifier.padding(top = 6.dp)
                        )
                        QrQuickActions(
                            enabled = currentProfile != null,
                            amount = temporaryAmount,
                            onFullScreen = { currentProfile?.let { fullScreenProfile = it } },
                            onShare = {
                                currentProfile?.let {
                                    QrPosterSharer.share(context, it, temporaryAmount)
                                }
                            },
                            onSetAmount = { requestSheetOpen = true },
                            onClearAmount = { temporaryAmount = null },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        TodayCollectionCard(
                            amount = todayCredit,
                            paymentCount = todayReceivedCount,
                            onClick = onOpenStats,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        if (!hasNotificationAccess) {
                            NotificationWarningBanner(
                                onGrant = {
                                    context.startActivity(
                                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    )
                                },
                                modifier = Modifier.padding(horizontal = 16.dp)
                            )
                        }
                        SmsReviewSection(
                            candidates = reviewCandidates,
                            onConfirm = onConfirmReview,
                            onDismiss = onDismissReview,
                            onOpenReview = onOpenReview,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
                item(key = "payments-header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Recent Received", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = onViewAll) { Text("View All") }
                    }
                }
                if (receivedTransactions.isEmpty()) {
                    item(key = "empty") {
                        EmptyPaymentsCard(modifier = Modifier.padding(horizontal = 16.dp))
                    }
                } else {
                    items(receivedTransactions, key = { it.id }) { transaction ->
                        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                            PaymentTransactionItem(
                                transaction = transaction,
                                onClick = { onTransactionClick(transaction) }
                            )
                            HorizontalDivider(
                                thickness = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant,
                                modifier = Modifier.padding(start = 68.dp)
                            )
                        }
                    }
                }
            }
            // Pinned summary: overlays the ledger once the header scrolls away, so the
            // list never re-lays out (and never jitters) while it appears.
            PinnedCollectionOverlay(
                visible = collapseFraction > 0.5f,
                todayCollection = todayCredit
            )
            BackToTopFab(
                visible = listState.firstVisibleItemIndex > 2,
                onClick = { scope.launch { listState.animateScrollToItem(0) } },
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 16.dp)
            )
        }
    }

    fullScreenProfile?.let { profile ->
        QrFullScreenDialog(
            profile = profile,
            amount = temporaryAmount,
            onDismiss = { fullScreenProfile = null }
        )
    }

    if (requestSheetOpen) {
        QrRequestSheet(
            profiles = qrProfiles,
            initialProfile = currentProfile,
            initialAmount = temporaryAmount,
            onDismiss = { requestSheetOpen = false },
            onShowQr = { profile, amount ->
                requestSheetOpen = false
                temporaryAmount = amount
                fullScreenProfile = profile
            }
        )
    }

    if (audioSheetOpen) {
        AudioControlSheet(onDismiss = { audioSheetOpen = false })
    }
}

@Composable
private fun HomeTopBar(
    alertMode: AlertMode,
    onSpeakerClick: () -> Unit,
    onSpeakerLongClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("UPI Speaker", style = MaterialTheme.typography.titleLarge)
        Spacer(modifier = Modifier.weight(1f))
        SpeakerStatusPill(
            alertMode = alertMode,
            onClick = onSpeakerClick,
            onLongClick = onSpeakerLongClick
        )
    }
}

/**
 * Compact status pill: tap opens the audio controls, long-press quick-mutes (or restores
 * the previous mode) with haptic feedback.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeakerStatusPill(
    alertMode: AlertMode,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val extended = LocalExtendedColors.current
    val haptic = LocalHapticFeedback.current
    val darkTheme = isSystemInDarkTheme()

    val dotColor = when (alertMode) {
        AlertMode.VOICE -> MaterialTheme.colorScheme.primary
        AlertMode.CHIME_ONLY -> if (darkTheme) Color(0xFFFBBF24) else Color(0xFF9A5B00)
        AlertMode.MUTED -> extended.textMuted
    }
    val label = when (alertMode) {
        AlertMode.VOICE -> "Active"
        AlertMode.CHIME_ONLY -> "Chime"
        AlertMode.MUTED -> "Muted"
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                }
            )
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp),
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Icon(
                imageVector = Icons.Rounded.Tune,
                contentDescription = "Audio settings",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}

/** Pinned replacement for the carousel once the header scrolls away. */
@Composable
private fun BoxScope.PinnedCollectionOverlay(visible: Boolean, todayCollection: Double) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(180)) + fadeIn(tween(180)),
        exit = shrinkVertically(tween(160)) + fadeOut(tween(120)),
        modifier = Modifier.align(Alignment.TopCenter)
    ) {
        PinnedCollectionBar(todayCollection = todayCollection)
    }
}

@Composable
private fun PinnedCollectionBar(todayCollection: Double) {
    Surface(color = MaterialTheme.colorScheme.background) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Today's Collection",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = " • ",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(todayCollection),
                    style = MaterialTheme.typography.titleSmall.tabularFigures(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            HorizontalDivider(
                thickness = 0.75.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )
        }
    }
}

@Composable
private fun QrQuickActions(
    enabled: Boolean,
    amount: String?,
    onFullScreen: () -> Unit,
    onShare: () -> Unit,
    onSetAmount: () -> Unit,
    onClearAmount: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickAction(
                icon = Icons.Rounded.Fullscreen,
                label = "Full screen",
                enabled = enabled,
                onClick = onFullScreen,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                icon = Icons.Rounded.Share,
                label = "Share",
                enabled = enabled,
                onClick = onShare,
                modifier = Modifier.weight(1f)
            )
            QuickAction(
                icon = Icons.Rounded.CurrencyRupee,
                label = if (amount == null) "Set amount" else "₹$amount",
                enabled = enabled,
                onClick = onSetAmount,
                modifier = Modifier.weight(1f)
            )
        }
        if (amount != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Collecting a fixed ₹$amount",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    TextButton(onClick = onClearAmount) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear amount",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val tint = if (enabled) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .height(44.dp)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                },
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Compact, tappable summary of today's incoming money, with a shortcut to the charts. */
@Composable
private fun TodayCollectionCard(
    amount: Double,
    paymentCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val extended = LocalExtendedColors.current
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "TODAY'S COLLECTION",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatCurrency(amount),
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp)
                        .tabularFigures(),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$paymentCount ${if (paymentCount == 1) "payment" else "payments"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = "Stats",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}

@Composable
private fun NotificationWarningBanner(onGrant: () -> Unit, modifier: Modifier = Modifier) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.fillMaxWidth().clickable(onClick = onGrant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NotificationsOff,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Notification access is off",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Text(
                    text = "Payments can't be announced until you enable it",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = "Enable",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
        }
    }
}

@Composable
private fun EmptyPaymentsCard(modifier: Modifier = Modifier) {
    val extended = LocalExtendedColors.current
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, extended.cardBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Inbox,
                contentDescription = null,
                tint = extended.textMuted,
                modifier = Modifier.size(34.dp)
            )
            Text(
                "No payments yet",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                "Incoming UPI payments will appear here automatically",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun BackToTopFab(
    visible: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(tween(180)) + fadeIn(tween(180)),
        exit = scaleOut(tween(140)) + fadeOut(tween(140)),
        modifier = modifier
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.primary,
            shadowElevation = 6.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onClick)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Top",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
        }
    }
}

