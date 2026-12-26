package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.browser.BrowserTab
import com.example.browser.buildDisplayHost
import com.example.ui.theme.PrivateViolet
import com.example.ui.theme.VortexEmber
import com.example.ui.theme.VortexTeal

@Composable
fun BrowserTopBar(
    tab: BrowserTab,
    shieldsEnabled: Boolean,
    onSubmitUrl: (String) -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenShields: () -> Unit,
    onOpenDownloadSheet: () -> Unit
) {
    var isFocused by remember { mutableStateOf(false) }
    var textValue by remember { mutableStateOf(if (tab.isHome) "" else tab.url) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(tab.id, tab.url, isFocused) {
        if (!isFocused) {
            textValue = if (tab.isHome) "" else tab.url
        }
    }

    val totalBlocked = tab.adsBlocked + tab.trackersBlocked
    val shieldColor by animateColorAsState(
        targetValue = when {
            tab.isPrivate -> PrivateViolet
            shieldsEnabled -> VortexEmber
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "shield_color"
    )

    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Omni-bar pill
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(
                            width = 1.dp,
                            color = if (isFocused) VortexEmber.copy(alpha = 0.8f)
                            else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = when {
                            isFocused || tab.isHome -> Icons.Rounded.Search
                            tab.isSecure -> Icons.Rounded.Lock
                            else -> Icons.Rounded.Search
                        },
                        contentDescription = if (tab.isSecure) "Secure HTTPS" else "Search",
                        tint = if (!isFocused && tab.isSecure) VortexTeal
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (textValue.isEmpty() && !isFocused) {
                            Text(
                                text = if (tab.isPrivate) "Private search or URL" else "Search or enter URL",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        val submitCurrent = {
                            val query = textValue.replace("\n", "").trim()
                            if (query.isNotEmpty()) {
                                focusManager.clearFocus()
                                isFocused = false
                                onSubmitUrl(query)
                            }
                        }

                        BasicTextField(
                            value = if (isFocused || tab.isHome) textValue else buildDisplayHost(tab.url),
                            onValueChange = { incoming ->
                                if (incoming.contains('\n')) {
                                    textValue = incoming.replace("\n", "")
                                    submitCurrent()
                                } else {
                                    textValue = incoming
                                }
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(VortexEmber),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Text,
                                imeAction = ImeAction.Search
                            ),
                            keyboardActions = KeyboardActions(
                                onGo = { submitCurrent() },
                                onSearch = { submitCurrent() },
                                onDone = { submitCurrent() },
                                onSend = { submitCurrent() }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .onPreviewKeyEvent { keyEvent ->
                                    if (keyEvent.type == KeyEventType.KeyDown &&
                                        (keyEvent.key == Key.Enter || keyEvent.key == Key.NumPadEnter)
                                    ) {
                                        submitCurrent()
                                        true
                                    } else {
                                        false
                                    }
                                }
                                .onFocusChanged { focusState ->
                                    isFocused = focusState.isFocused
                                    if (focusState.isFocused && !tab.isHome) {
                                        textValue = tab.url
                                    }
                                }
                                .testTag("omni_url_input")
                        )
                    }

                    if (isFocused && textValue.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                val query = textValue.replace("\n", "").trim()
                                if (query.isNotEmpty()) {
                                    focusManager.clearFocus()
                                    isFocused = false
                                    onSubmitUrl(query)
                                }
                            },
                            modifier = Modifier.testTag("submit_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                contentDescription = "Search or go",
                                tint = VortexEmber,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = { textValue = "" },
                            modifier = Modifier.testTag("clear_url_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear address",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (!tab.isHome) {
                        IconButton(
                            onClick = onReloadOrStop,
                            modifier = Modifier.testTag("reload_stop_button")
                        ) {
                            Icon(
                                imageVector = if (tab.isLoading) Icons.Rounded.Close else Icons.Rounded.Refresh,
                                contentDescription = if (tab.isLoading) "Stop loading" else "Reload page",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }

                // Quick Download button when on a YouTube video page
                AnimatedVisibility(
                    visible = tab.isYoutubeVideo,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(VortexEmber.copy(alpha = 0.16f))
                            .border(1.dp, VortexEmber.copy(alpha = 0.55f), CircleShape)
                            .clickable(onClick = onOpenDownloadSheet)
                            .testTag("topbar_download_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download MP4 video",
                            tint = VortexEmber,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Vortex Shields Badge (with live blocked count)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenShields)
                        .testTag("shields_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Vortex AdBlock Shields",
                        tint = shieldColor,
                        modifier = Modifier.size(24.dp)
                    )
                    if (totalBlocked > 0 && shieldsEnabled) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 6.dp, end = 4.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(VortexTeal)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = if (totalBlocked > 99) "99+" else totalBlocked.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.background
                            )
                        }
                    }
                }
            }

            if (tab.isLoading && tab.progress in 1..99) {
                LinearProgressIndicator(
                    progress = { tab.progress / 100f },
                    color = VortexEmber,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }
        }
    }
}
