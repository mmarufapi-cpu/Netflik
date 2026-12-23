package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.SettingsBrightness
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.player.StreamSources
import com.example.ui.components.CustomizationSheet
import com.example.ui.components.NetflikLockup
import com.example.ui.components.NetflikNavIcons
import com.example.ui.components.ShareAppDialog
import com.example.ui.components.openTmdbTokenPage
import com.example.ui.theme.AccentColorOption
import com.example.ui.theme.AppFontOption
import com.example.ui.theme.AppearanceConfig
import com.example.ui.theme.HeroFontOption
import com.example.ui.theme.HeroTitleMode
import com.example.ui.theme.TextScaleOption

@Composable
fun SettingsScreen(
    selectedProfileIndex: Int,
    themeMode: String,
    autoplayNext: Boolean,
    preferredSourceId: String,
    customTokenSaved: Boolean,
    hasDefaultToken: Boolean,
    recentSearchCount: Int,
    onSelectProfile: (Int) -> Unit,
    onSelectThemeMode: (String) -> Unit,
    onToggleAutoplay: (Boolean) -> Unit,
    onOpenTokenDialog: () -> Unit,
    onSelectDefaultSource: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onOpenTvMode: () -> Unit = {},
    remindersEnabled: Boolean = true,
    onToggleReminders: (Boolean) -> Unit = {},
    appearanceConfig: AppearanceConfig = AppearanceConfig(),
    onSelectAppFont: (AppFontOption) -> Unit = {},
    onSelectHeroFont: (HeroFontOption) -> Unit = {},
    onSelectHeroTitleMode: (HeroTitleMode) -> Unit = {},
    onSelectAccentColor: (AccentColorOption) -> Unit = {},
    onSelectTextScale: (TextScaleOption) -> Unit = {},
    onToggleScrollAnimations: (Boolean) -> Unit = {},
    onToggleHeroAutoRotate: (Boolean) -> Unit = {},
    onResetAppearanceDefaults: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var showSourcePicker by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showShareDialog by remember { mutableStateOf(false) }
    var showCustomizationSheet by remember { mutableStateOf(false) }

    val reminderPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            onToggleReminders(true)
        } else {
            Toast.makeText(
                context,
                context.getString(R.string.reminders_permission_denied),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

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

        item(key = "setting_appearance") {
            AppearanceSelectorRow(
                selectedMode = themeMode,
                onSelectMode = onSelectThemeMode,
            )
        }

        item(key = "setting_customize") {
            SettingsArrowRow(
                title = "Customize",
                subtitle = "${appearanceConfig.appFont.label} · ${appearanceConfig.heroFont.label} · ${appearanceConfig.accentColor.label}",
                onClick = { showCustomizationSheet = true },
                testTag = "settings_customize_row",
            )
        }

        item(key = "setting_tv_mode") {
            SettingsArrowRow(
                title = stringResource(R.string.tv_mode_label),
                subtitle = stringResource(R.string.settings_tv_mode_sub),
                onClick = onOpenTvMode,
                trailingIcon = Icons.Rounded.LiveTv,
                trailingTint = MaterialTheme.colorScheme.onSurfaceVariant,
                testTag = "settings_tv_mode_row",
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

        item(key = "setting_reminders") {
            SettingsSwitchRow(
                title = stringResource(R.string.settings_reminders_title),
                subtitle = stringResource(R.string.settings_reminders_sub),
                checked = remindersEnabled,
                onCheckedChange = { wantOn ->
                    if (!wantOn) {
                        onToggleReminders(false)
                    } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.POST_NOTIFICATIONS,
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) onToggleReminders(true)
                        else reminderPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        onToggleReminders(true)
                    }
                },
                testTag = "settings_reminders_row",
            )
        }

        item(key = "setting_source") {
            SettingsArrowRow(
                title = "Default player stream",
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

        item(key = "setting_share") {
            SettingsArrowRow(
                title = stringResource(R.string.settings_share_title),
                subtitle = stringResource(R.string.settings_share_sub),
                onClick = { showShareDialog = true },
                testTag = "settings_share_row",
            )
        }

        item(key = "setting_about") {
            SettingsArrowRow(
                title = "About Netflik",
                subtitle = "Version ${com.example.BuildConfig.VERSION_NAME} · TMDB powered",
                onClick = { showAboutDialog = true },
                testTag = "settings_about_row",
            )
        }
    }

    if (showShareDialog) {
        ShareAppDialog(onDismiss = { showShareDialog = false })
    }

    if (showCustomizationSheet) {
        CustomizationSheet(
            config = appearanceConfig,
            onSelectThemeMode = onSelectThemeMode,
            onSelectAppFont = onSelectAppFont,
            onSelectHeroFont = onSelectHeroFont,
            onSelectHeroTitleMode = onSelectHeroTitleMode,
            onSelectAccentColor = onSelectAccentColor,
            onSelectTextScale = onSelectTextScale,
            onToggleScrollAnimations = onToggleScrollAnimations,
            onToggleHeroAutoRotate = onToggleHeroAutoRotate,
            onResetDefaults = onResetAppearanceDefaults,
            onDismiss = { showCustomizationSheet = false },
        )
    }

    if (showSourcePicker) {
        AlertDialog(
            onDismissRequest = { showSourcePicker = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            title = { Text("Default Stream") },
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
                                    imageVector = Icons.Rounded.AutoMode,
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
                    text = "Netflik v${com.example.BuildConfig.VERSION_NAME}\n\nStream movies & TV shows using your own TMDB Read Access Token with built-in multi-stream playback, offline downloads, and ad blocking.",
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
fun AppearanceSelectorRow(
    selectedMode: String,
    onSelectMode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = listOf(
        Triple("light", stringResource(R.string.theme_light), Icons.Rounded.LightMode),
        Triple("dark", stringResource(R.string.theme_dark), Icons.Rounded.DarkMode),
        Triple("system", stringResource(R.string.theme_system), Icons.Rounded.SettingsBrightness),
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_appearance_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                options.forEach { (id, label, icon) ->
                    val selected = selectedMode.equals(id, ignoreCase = true)
                    val bg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onBackground else Color.Transparent,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "theme_pill_bg",
                    )
                    val fg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onSurface,
                        animationSpec = tween(220, easing = FastOutSlowInEasing),
                        label = "theme_pill_fg",
                    )
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(bg)
                            .clickable { onSelectMode(id) }
                            .testTag("theme_mode_$id"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = fg,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(2.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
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
    val density = androidx.compose.ui.platform.LocalDensity.current
    val knobOffsetPx by animateFloatAsState(
        targetValue = with(density) { (if (checked) 21.dp else 3.dp).toPx() },
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "switch_knob_px",
    )
    val topOffsetPx = with(density) { 3.dp.toPx() }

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
                        .graphicsLayer {
                            translationX = knobOffsetPx
                            translationY = topOffsetPx
                        }
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White),
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
    }
}
