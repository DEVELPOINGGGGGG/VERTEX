package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.browser.YoutubeExtrasState
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal
import kotlin.math.abs

private val SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 2.5f, 3.0f)
private val SLEEP_TIMER_OPTIONS = listOf(0, 15, 30, 45, 60)

@Composable
fun YoutubeExtrasCard(
    extras: YoutubeExtrasState,
    onSetSpeed: (Float) -> Unit,
    onToggleLoop: (Boolean) -> Unit,
    onToggleAudioOnly: (Boolean) -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeCount = buildList {
        if (abs(extras.playbackSpeed - 1.0f) > 0.05f) add(1)
        if (extras.loopEnabled) add(1)
        if (extras.audioOnlyMode) add(1)
        if (extras.sleepTimerRemainingSec > 0) add(1)
    }.size

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = 1.dp,
                color = if (activeCount > 0) VortexTeal.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                shape = RoundedCornerShape(18.dp)
            )
            .testTag("youtube_extras_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(VortexTeal.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = VortexTeal,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Player Controls & Extras",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (extras.sleepTimerRemainingSec > 0) {
                            "Sleep timer: ${formatCountdown(extras.sleepTimerRemainingSec)} left"
                        } else {
                            "Loop, audio-only mode, speed up to 3x & sleep timer"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (extras.sleepTimerRemainingSec > 0) VortexEmber
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Loop Video toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RepeatOne,
                    contentDescription = null,
                    tint = if (extras.loopEnabled) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Loop Video",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Continuously repeat the current video or song",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = extras.loopEnabled,
                    onCheckedChange = onToggleLoop,
                    colors = SwitchDefaults.colors(checkedTrackColor = VortexTeal),
                    modifier = Modifier.testTag("yt_extras_loop_switch")
                )
            }

            // Audio-Only Mode toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (extras.audioOnlyMode) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Audio-Only Mode",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Dims video display for battery & music listening",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = extras.audioOnlyMode,
                    onCheckedChange = onToggleAudioOnly,
                    colors = SwitchDefaults.colors(checkedTrackColor = VortexTeal),
                    modifier = Modifier.testTag("yt_extras_audio_only_switch")
                )
            }

            // Playback Speed chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = VortexTeal,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Playback Speed",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SPEED_OPTIONS.forEach { speed ->
                        val selected = abs(extras.playbackSpeed - speed) < 0.05f
                        val label = if (speed == speed.toInt().toFloat()) {
                            "${speed.toInt()}x"
                        } else {
                            "${speed}x"
                        }
                        FilterChip(
                            selected = selected,
                            onClick = { onSetSpeed(speed) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = VortexTeal.copy(alpha = 0.22f),
                                selectedLabelColor = VortexTeal
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("yt_speed_chip_${label}")
                        )
                    }
                }
            }

            // Sleep Timer chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = if (extras.sleepTimerRemainingSec > 0) VortexEmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Sleep Timer",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SLEEP_TIMER_OPTIONS.forEach { mins ->
                        val selected = if (mins == 0) {
                            extras.sleepTimerRemainingSec <= 0
                        } else {
                            extras.sleepTimerMinutes == mins && extras.sleepTimerRemainingSec > 0
                        }
                        val label = if (mins == 0) "Off" else "${mins}m"
                        FilterChip(
                            selected = selected,
                            onClick = { onSetSleepTimer(mins) },
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = if (mins == 0) {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                } else {
                                    VortexEmber.copy(alpha = 0.22f)
                                },
                                selectedLabelColor = if (mins == 0) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    VortexEmber
                                }
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("yt_sleep_chip_${mins}m")
                        )
                    }
                }
            }
        }
    }
}

private fun formatCountdown(totalSec: Int): String {
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format("%d:%02d", m, s)
}
