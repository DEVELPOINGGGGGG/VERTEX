package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.VolumeOff
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.service.YoutubeAdSkipAccessibilityService
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal

/**
 * Controls for skipping & muting ads inside the official Google YouTube Android app
 * (`com.google.android.youtube`) via Android's AccessibilityService.
 */
@Composable
fun OfficialYoutubeAppSkipperCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isServiceActive by remember {
        mutableStateOf(YoutubeAdSkipAccessibilityService.isEnabled(context))
    }
    var autoMuteEnabled by remember {
        mutableStateOf(YoutubeAdSkipAccessibilityService.isAutoMuteEnabled(context))
    }
    var screenOffHandoffEnabled by remember {
        mutableStateOf(YoutubeAdSkipAccessibilityService.isScreenOffHandoffEnabled(context))
    }
    var skippedCount by remember {
        mutableIntStateOf(YoutubeAdSkipAccessibilityService.getSkippedCount(context))
    }
    var lastStatus by remember {
        mutableStateOf(YoutubeAdSkipAccessibilityService.getLastStatus(context))
    }
    var isBatteryUnrestricted by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                context.getSystemService(PowerManager::class.java)
                    ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
            } else true
        )
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isServiceActive = YoutubeAdSkipAccessibilityService.isEnabled(context)
                autoMuteEnabled = YoutubeAdSkipAccessibilityService.isAutoMuteEnabled(context)
                screenOffHandoffEnabled = YoutubeAdSkipAccessibilityService.isScreenOffHandoffEnabled(context)
                skippedCount = YoutubeAdSkipAccessibilityService.getSkippedCount(context)
                lastStatus = YoutubeAdSkipAccessibilityService.getLastStatus(context)
                isBatteryUnrestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    context.getSystemService(PowerManager::class.java)
                        ?.isIgnoringBatteryOptimizations(context.packageName) ?: true
                } else true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isServiceActive) VortexTeal.copy(alpha = 0.55f)
                else VortexEmber.copy(alpha = 0.4f),
                RoundedCornerShape(18.dp)
            )
            .testTag("official_yt_skipper_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(
                            (if (isServiceActive) VortexTeal else VortexEmber).copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        tint = if (isServiceActive) VortexTeal else VortexEmber,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Official YouTube App Ad Skipper",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (isServiceActive) {
                            "ACTIVE • $skippedCount ads skipped in YouTube app"
                        } else {
                            "Auto-clicks Skip & mutes ads in Google's YouTube app"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isServiceActive) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = (if (isServiceActive) VortexTeal else Color.Gray).copy(alpha = 0.2f)
                ) {
                    Text(
                        text = if (isServiceActive) "ON" else "OFF",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isServiceActive) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = if (autoMuteEnabled) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-mute ads in YouTube app",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Silences media volume until the ad ends",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = autoMuteEnabled,
                    onCheckedChange = { enabled ->
                        autoMuteEnabled = enabled
                        YoutubeAdSkipAccessibilityService.setAutoMuteEnabled(context, enabled)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = VortexTeal),
                    modifier = Modifier.testTag("yt_app_auto_mute_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Headphones,
                    contentDescription = null,
                    tint = if (screenOffHandoffEnabled) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Play in background on screen off",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "When you lock your phone in YouTube, Vortex opens the video at that time & plays audio",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = screenOffHandoffEnabled,
                    onCheckedChange = { enabled ->
                        screenOffHandoffEnabled = enabled
                        YoutubeAdSkipAccessibilityService.setScreenOffHandoffEnabled(context, enabled)
                    },
                    colors = SwitchDefaults.colors(checkedTrackColor = VortexTeal),
                    modifier = Modifier.testTag("yt_app_screen_off_handoff_switch")
                )
            }

            Button(
                onClick = { YoutubeAdSkipAccessibilityService.openAccessibilitySettings(context) },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isServiceActive) VortexTeal else VortexEmber,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("enable_yt_app_skipper_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.AccessibilityNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isServiceActive) "Manage in Accessibility Settings" else "Enable for Official YouTube App",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (!isBatteryUnrestricted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            context.startActivity(intent)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("battery_unrestricted_button")
                ) {
                    Text(
                        text = "Allow Unrestricted Battery (Stops 10s Pause)",
                        style = MaterialTheme.typography.labelMedium,
                        color = VortexEmber
                    )
                }
            }

            if (lastStatus.isNotBlank()) {
                Text(
                    text = "Status: $lastStatus",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = VortexTeal
                )
            }

            Text(
                text = "Screen-off handoff watches only the official YouTube app while enabled. When you lock the screen during playback, Vortex opens that video & continues ad-free audio in the background (you can also tap Share → Vortex inside YouTube for an instant exact link). On Android 13+, if Accessibility is greyed out, open App Info → ⋮ → Allow restricted settings first.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
