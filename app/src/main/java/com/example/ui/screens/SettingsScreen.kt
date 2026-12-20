package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.player.StreamSources
import com.example.ui.components.NetflikLockup
import com.example.ui.components.NetflikNavIcons
import com.example.ui.components.openTmdbTokenPage

@Composable
fun SettingsScreen(
    selectedProfileIndex: Int,
    darkMode: Boolean,
    autoplayNext: Boolean,
    preferredSourceId: String,
    customTokenSaved: Boolean,
    hasDefaultToken: Boolean,
    recentSearchCount: Int,
    onSelectProfile: (Int) -> Unit,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onOpenTokenDialog: () -> Unit,
    onSelectDefaultSource: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSourcePicker by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }

    val tokenStatusSub = when {
        customTokenSaved -> stringResource(R.string.token_status_saved)
        hasDefaultToken -> stringResource(R.string.token_status_default)
        else -> stringResource(R.string.token_status_missing)
    }
    val currentSourceLabel = remember(preferredSourceId) {
        if (preferredSourceId == AUTO_SOURCE_ID) {
            "Auto (Recommended)"
        } else {
            StreamSources.sources.find { it.id == preferredSourceId }?.label ?: "Auto (Recommended)"
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 120.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = NetflikNavIcons.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                NetflikLockup(heightDp = 28)
            }
            Spacer(modifier = Modifier.height(20.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
        }

        item(key = "setting_dark_mode") {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_dark_mode),
                subtitle = stringResource(
                    if (darkMode) R.string.settings_dark_mode_sub_on else R.string.settings_dark_mode_sub_off
                ),
                checked = darkMode,
                onCheckedChange = onToggleDarkMode,
                testTag = "settings_dark_mode_row",
            )
        }

        item(key = "setting_token") {
            SettingsArrowRow(
                title = stringResource(R.string.token_settings_title),
                subtitle = tokenStatusSub,
                onClick = onOpenTokenDialog,
                testTag = "settings_token_row",
            )
        }

        item(key = "setting_get_token") {
            SettingsArrowRow(
                title = stringResource(R.string.token_get_row_title),
                subtitle = stringResource(R.string.token_get_row_sub),
                onClick = { openTmdbTokenPage(context) },
                trailingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                trailingTint = MaterialTheme.colorScheme.primary,
                testTag = "settings_get_token_row",
            )
        }

        item(key = "setting_autoplay") {
            SettingsSwitchRow(
                title = "Autoplay next episode",
                subtitle = "Starts after the credits",
                checked = autoplayNext,
                onCheckedChange = onToggleAutoplay,
                testTag = "settings_autoplay_row",
            )
        }

        item(key = "setting_source") {
            SettingsArrowRow(
                title = "Default player source",
                subtitle = currentSourceLabel,
                onClick = { showSourcePicker = true },
                testTag = "settings_source_row",
            )
        }

        item(key = "setting_clear_search") {
            SettingsArrowRow(
                title = "Clear recent searches",
                subtitle = if (recentSearchCount == 0) "No saved searches" else "$recentSearchCount saved",
                onClick = onClearRecentSearches,
                testTag = "settings_clear_search_row",
            )
        }

        item(key = "setting_about") {
            SettingsArrowRow(
                title = "About Netflik",
                subtitle = "Version 1.0 · TMDB powered",
                onClick = { showAboutDialog = true },
                testTag = "settings_about_row",
            )
        }
    }

    if (showSourcePicker) {
        AlertDialog(
            onDismissRequest = { showSourcePicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Default Source") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val autoSelected = preferredSourceId == AUTO_SOURCE_ID
                    Surface(
                        onClick = {
                            onSelectDefaultSource(AUTO_SOURCE_ID)
                            showSourcePicker = false
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = if (autoSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainer
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Auto (Recommended)",
                                    color = if (autoSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (autoSelected) FontWeight.Bold else FontWeight.Medium,
                                )
                            }
                            if (autoSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    StreamSources.sources.filter { it.idType == "tmdb" }.forEach { src ->
                        val selected = src.id == preferredSourceId
                        Surface(
                            onClick = {
                                onSelectDefaultSource(src.id)
                                showSourcePicker = false
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = src.label,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSourcePicker = false }) {
                    Text("Done")
                }
            },
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.logo_netflik_n),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(34.dp),
                    )
                    Text("Netflik")
                }
            },
            text = {
                Text(
                    text = "Stream movies & TV shows using your own TMDB Read Access Token with built-in multi-source playback and ad blocking.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("OK")
                }
            },
        )
    }
}

@Composable
private fun SettingsArrowRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
    trailingTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 17.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                tint = trailingTint,
                modifier = Modifier.size(20.dp),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    val trackColor by animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        label = "switch_track",
    )
    val knobOffset by animateDpAsState(
        targetValue = if (checked) 21.dp else 3.dp,
        label = "switch_knob",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 17.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(trackColor),
            ) {
                Box(
                    modifier = Modifier
                        .offset(x = knobOffset, y = 3.dp)
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}
