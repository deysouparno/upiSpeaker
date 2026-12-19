package com.example.upispeaker.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.upispeaker.AlertMode
import com.example.upispeaker.AudioRouteMode
import com.example.upispeaker.SoundboxChime
import com.example.upispeaker.SpeakerServices
import com.example.upispeaker.SpeakerSettings
import com.example.upispeaker.core.ui.components.SegmentedFilter
import com.example.upispeaker.core.ui.theme.tabularFigures
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Audio controls for the soundbox, opened from the Home status pill.
 *
 * Every control edits a local [SpeakerSettings] draft; nothing is written to disk until
 * **Save** is pressed, so swiping the sheet away discards the changes. The Test button
 * previews the draft without persisting it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioControlSheet(onDismiss: () -> Unit) {
    val preferences = remember { SpeakerServices.preferences }
    val settings by preferences.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    // The draft lives as long as the sheet: closing without Save throws it away.
    var draft by remember { mutableStateOf(settings) }

    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showEndPicker by rememberSaveable { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        // Open the whole control panel at once instead of the half-height peek.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Audio Control",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Changes apply when you save",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            SegmentedFilter(
                options = AlertMode.entries.map { it.label },
                selectedIndex = draft.alertMode.ordinal,
                onSelect = { draft = draft.copy(alertMode = AlertMode.entries[it]) },
                modifier = Modifier.fillMaxWidth()
            )

            SettingToggle(
                title = "Override device volume",
                subtitle = "Follows phone volume when off",
                checked = draft.overrideDeviceVolume,
                onCheckedChange = { draft = draft.copy(overrideDeviceVolume = it) },
                modifier = Modifier.padding(horizontal = 4.dp)
            )

            AnimatedVisibility(
                visible = draft.overrideDeviceVolume,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Alert Volume", style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = "${draft.targetAlertVolumePercent}%",
                            style = MaterialTheme.typography.labelMedium.tabularFigures(),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Slider(
                        value = draft.targetAlertVolumePercent.toFloat(),
                        onValueChange = {
                            draft = draft.copy(targetAlertVolumePercent = it.roundToInt())
                        },
                        valueRange = SpeakerSettings.MIN_ALERT_VOLUME_PERCENT.toFloat()..
                            SpeakerSettings.MAX_ALERT_VOLUME_PERCENT.toFloat()
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    scope.launch {
                        // Previews the draft: isTest bypasses quiet hours and silent mode,
                        // settingsOverride keeps unsaved changes out of the real store.
                        SpeakerServices.announcer.announce(
                            "Rupees 250 received on Pay T M",
                            isTest = true,
                            settingsOverride = draft
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.size(8.dp))
                Text("Test Alert")
            }

            // The remaining guards share one card with hairline dividers.
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh
            ) {
                Column {
                    if (draft.alertMode == AlertMode.VOICE) {
                        SettingToggle(
                            title = "Play chime before voice",
                            subtitle = "Bell tone, then the spoken amount",
                            checked = draft.playChimeBeforeVoice,
                            onCheckedChange = {
                                draft = draft.copy(playChimeBeforeVoice = it)
                            },
                            onPreview = { scope.launch { SoundboxChime.playChime() } },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        GuardDivider()
                    }
                    SettingToggle(
                        title = "Mute on Silent / Vibrate",
                        subtitle = "No audio unless the ringer is on",
                        checked = draft.respectSilentAndVibrate,
                        onCheckedChange = {
                            draft = draft.copy(respectSilentAndVibrate = it)
                        },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    GuardDivider()
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            "Audio Output",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        SegmentedFilter(
                            options = AudioRouteMode.entries.map { it.label },
                            selectedIndex = draft.audioRouteMode.ordinal,
                            onSelect = {
                                draft = draft.copy(audioRouteMode = AudioRouteMode.entries[it])
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    GuardDivider()
                    SettingToggle(
                        title = "Quiet Hours",
                        subtitle = "No announcements in this window; payments are still saved",
                        checked = draft.quietHoursEnabled,
                        onCheckedChange = { draft = draft.copy(quietHoursEnabled = it) },
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                    if (draft.quietHoursEnabled) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            TimeField(
                                label = "Start",
                                hour = draft.quietHoursStartHour,
                                minute = draft.quietHoursStartMinute,
                                onClick = { showStartPicker = true },
                                modifier = Modifier.weight(1f)
                            )
                            TimeField(
                                label = "End",
                                hour = draft.quietHoursEndHour,
                                minute = draft.quietHoursEndMinute,
                                onClick = { showEndPicker = true },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Button(
                onClick = {
                    preferences.update { draft }
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Text(
                    "Save",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showStartPicker) {
        QuietHoursTimePicker(
            title = "Quiet hours start",
            initialHour = draft.quietHoursStartHour,
            initialMinute = draft.quietHoursStartMinute,
            onDismiss = { showStartPicker = false },
            onConfirm = { hour, minute ->
                draft = draft.copy(quietHoursStartHour = hour, quietHoursStartMinute = minute)
                showStartPicker = false
            }
        )
    }
    if (showEndPicker) {
        QuietHoursTimePicker(
            title = "Quiet hours end",
            initialHour = draft.quietHoursEndHour,
            initialMinute = draft.quietHoursEndMinute,
            onDismiss = { showEndPicker = false },
            onConfirm = { hour, minute ->
                draft = draft.copy(quietHoursEndHour = hour, quietHoursEndMinute = minute)
                showEndPicker = false
            }
        )
    }
}

@Composable
private fun GuardDivider() {
    HorizontalDivider(
        thickness = 0.75.dp,
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    onPreview: (() -> Unit)? = null
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onPreview != null) {
            IconButton(onClick = onPreview) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsActive,
                    contentDescription = "Preview chime",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TimeField(
    label: String,
    hour: Int,
    minute: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.clip(shape).clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format(Locale.US, "%02d:%02d", hour, minute),
                style = MaterialTheme.typography.titleSmall.tabularFigures(),
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuietHoursTimePicker(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
