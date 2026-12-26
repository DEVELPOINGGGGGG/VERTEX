package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserTab
import com.example.browser.YoutubeExtrasState
import com.example.browser.buildDisplayHost
import com.example.data.prefs.BrowserSettings
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShieldsSheet(
    tab: BrowserTab,
    settings: BrowserSettings,
    onDismiss: () -> Unit,
    onToggleShields: (Boolean) -> Unit,
    onToggleYoutubeAdBlock: (Boolean) -> Unit,
    onToggleCosmetic: (Boolean) -> Unit,
    onToggleCookies: (Boolean) -> Unit,
    onToggleBackgroundPlay: (Boolean) -> Unit,
    onToggleAutoPip: (Boolean) -> Unit,
    onToggleDesktop: (Boolean) -> Unit,
    onOpenExtensions: () -> Unit,
    onBoostAdBlock: (() -> Unit)? = null,
    youtubeExtras: YoutubeExtrasState = YoutubeExtrasState(),
    onSetPlaybackSpeed: (Float) -> Unit = {},
    onToggleLoopVideo: (Boolean) -> Unit = {},
    onToggleAudioOnlyMode: (Boolean) -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val pageBlocked = tab.adsBlocked + tab.trackersBlocked

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(CircleShape)
                        .background(
                            if (settings.shieldsEnabled) VortexEmber.copy(alpha = 0.18f)
                            else MaterialTheme.colorScheme.surfaceVariant
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (settings.shieldsEnabled) VortexEmber else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = buildDisplayHost(tab.url),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1
                    )
                    Text(
                        text = if (settings.shieldsEnabled) "Shields are UP for this site"
                        else "Shields are paused",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (settings.shieldsEnabled) VortexTeal else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = settings.shieldsEnabled,
                    onCheckedChange = onToggleShields,
                    colors = SwitchDefaults.colors(checkedTrackColor = VortexEmber),
                    modifier = Modifier.testTag("shields_master_switch")
                )
            }

            // Blocked Counter Banner
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = pageBlocked.toString(),
                            style = MaterialTheme.typography.displaySmall,
                            color = VortexTeal,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Ads & trackers blocked on this page",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "${tab.adsBlocked} ads",
                            style = MaterialTheme.typography.labelMedium,
                            color = VortexEmber
                        )
                        Text(
                            text = "${tab.trackersBlocked} trackers",
                            style = MaterialTheme.typography.labelMedium,
                            color = VortexTeal
                        )
                    }
                }
            }

            if (onBoostAdBlock != null) {
                androidx.compose.material3.Button(
                    onClick = {
                        onBoostAdBlock()
                        onDismiss()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = VortexEmber,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("boost_youtube_adblock_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "  Force Enable & Sweep YouTube Ads",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            ShieldToggleRow(
                icon = Icons.Rounded.Block,
                title = "All-Websites Ad & Popup Blocker",
                subtitle = "Blocks banner ads, popups, redirects & ad scripts on every site",
                checked = settings.cosmeticFilteringEnabled,
                onCheckedChange = onToggleCosmetic,
                accent = VortexTeal
            )
            ShieldToggleRow(
                icon = Icons.Rounded.PlayCircle,
                title = "YouTube Ad-Free Shield",
                subtitle = "Extra rules stripping pre-roll, mid-roll & Shorts ads",
                checked = settings.youtubeAdBlockEnabled,
                onCheckedChange = onToggleYoutubeAdBlock,
                accent = VortexEmber
            )
            ShieldToggleRow(
                icon = Icons.Rounded.Cookie,
                title = "Block Third-Party Cookies",
                subtitle = "Prevent cross-site ad profiling & tracking",
                checked = settings.blockThirdPartyCookies,
                onCheckedChange = onToggleCookies
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            ShieldToggleRow(
                icon = Icons.Rounded.Headphones,
                title = "Background Playback",
                subtitle = "Keep YouTube audio playing with screen off or in other apps",
                checked = settings.backgroundPlayEnabled,
                onCheckedChange = onToggleBackgroundPlay,
                accent = VortexTeal
            )
            ShieldToggleRow(
                icon = Icons.Rounded.PictureInPictureAlt,
                title = "Auto Picture-in-Picture",
                subtitle = "Pop video into a floating window when leaving app",
                checked = settings.autoPipEnabled,
                onCheckedChange = onToggleAutoPip,
                accent = VortexTeal
            )
            ShieldToggleRow(
                icon = Icons.Rounded.DesktopWindows,
                title = "Desktop Site",
                subtitle = "Request desktop layout for this tab",
                checked = settings.desktopMode,
                onCheckedChange = onToggleDesktop
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))

            YoutubeExtrasCard(
                extras = youtubeExtras,
                onSetSpeed = onSetPlaybackSpeed,
                onToggleLoop = onToggleLoopVideo,
                onToggleAudioOnly = onToggleAudioOnlyMode,
                onSetSleepTimer = onSetSleepTimerMinutes
            )

            OfficialYoutubeAppSkipperCard()

            Spacer(modifier = Modifier.height(4.dp))

            TextButton(
                onClick = {
                    onDismiss()
                    onOpenExtensions()
                },
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("shields_manage_extensions_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Extension,
                    contentDescription = null,
                    tint = VortexEmber,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "  Manage AdBlock Extensions & Filter Lists",
                    color = VortexEmber,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun ShieldToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    accent: Color = VortexEmber
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent)
        )
    }
}
