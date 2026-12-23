package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.example.R
import com.example.data.EpisodeItem
import com.example.data.SeasonSummary
import com.example.player.PlayerSource
import com.example.player.PlayerTrackBridge
import com.example.player.PlayerTracksSnapshot
import com.example.player.StreamSources
import com.example.ui.components.DelayedNetflikPlaceholder
import com.example.ui.components.NetflikImagePlaceholder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerStreamsSheet(
    isMovie: Boolean,
    imdbId: String?,
    isAutoMode: Boolean,
    selectedMode: String,
    activeSource: PlayerSource,
    autoDisplayLabel: String,
    isChecking: Boolean,
    onDismiss: () -> Unit,
    onSelectMode: (String) -> Unit,
    isSourceUsable: (String, Boolean, String?) -> Boolean,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.streams_sheet_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Text(
                text = stringResource(R.string.streams_sheet_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = AUTO_SOURCE_ID) {
                    AutoSourceRow(
                        selected = isAutoMode,
                        titleLabel = if (isAutoMode) autoDisplayLabel else stringResource(R.string.stream_auto_title),
                        activeLabel = activeSource.label,
                        isChecking = isChecking,
                        onClick = { onSelectMode(AUTO_SOURCE_ID) },
                    )
                }
                items(StreamSources.sources, key = { it.id }) { source ->
                    val usable = isSourceUsable(source.id, isMovie, imdbId)
                    val selected = !isAutoMode && source.id == selectedMode
                    NetflikSourceRow(
                        source = source,
                        isMovie = isMovie,
                        selected = selected,
                        usable = usable,
                        onClick = {
                            if (usable) onSelectMode(source.id)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun AutoSourceRow(
    selected: Boolean,
    titleLabel: String,
    activeLabel: String,
    isChecking: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = BorderStroke(
            1.5.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_source_auto"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f).padding(end = 10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoMode,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text(
                        text = titleLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = when {
                            selected && isChecking -> stringResource(R.string.stream_auto_desc_checking, activeLabel)
                            selected -> stringResource(R.string.stream_auto_desc_active, activeLabel)
                            else -> stringResource(R.string.stream_auto_desc_idle)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            SelectionRadioCircle(selected = selected)
        }
    }
}

@Composable
private fun NetflikSourceRow(
    source: PlayerSource,
    isMovie: Boolean,
    selected: Boolean,
    usable: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = usable,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        border = BorderStroke(
            1.5.dp,
            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sheet_source_${source.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = source.label,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (usable) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                )
                Text(
                    text = when {
                        !isMovie && source.movieOnly -> stringResource(R.string.source_unavailable_tv)
                        source.idType == "kinopoisk" -> stringResource(R.string.source_needs_kp)
                        source.idType == "imdb" && !usable -> stringResource(R.string.source_needs_imdb)
                        source.idType == "imdb" -> "IMDb ID · HD"
                        else -> "TMDB ID · HD"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            SelectionRadioCircle(selected = selected)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PlayerAudioSubtitlesSheet(
    tracks: PlayerTracksSnapshot,
    preferredAudioLang: String,
    preferredSubtitleLang: String,
    selectedSpeed: Float,
    onDismiss: () -> Unit,
    onSelectLiveAudio: (index: Int, langCode: String) -> Unit,
    onSelectPreferredAudio: (langCode: String) -> Unit,
    onSelectLiveSubtitle: (selector: String, langCode: String) -> Unit,
    onSelectPreferredSubtitle: (langCode: String) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onOpenStreamsSheet: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "header") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.action_audio_subtitles),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.sheet_audio_sub_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Simple 1-tap AUDIO section (live tracks if stream exposes them, else clean preferred language chips)
            item(key = "audio_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sheet_audio_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (tracks.audioTracks.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            tracks.audioTracks.forEach { track ->
                                SimpleTrackRow(
                                    label = track.displayName,
                                    selected = track.active,
                                    onClick = {
                                        onSelectLiveAudio(
                                            track.index,
                                            track.language.ifBlank { track.label }.lowercase(),
                                        )
                                    },
                                    testTag = "audio_track_${track.index}",
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlayerTrackBridge.commonAudioOptions.forEach { opt ->
                                val selected = preferredAudioLang.equals(opt.code, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectPreferredAudio(opt.code) },
                                    label = { Text(opt.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag("pref_audio_${opt.code}"),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "div_1") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Simple 1-tap SUBTITLES section
            item(key = "sub_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ClosedCaption,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sheet_subtitles_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (tracks.subtitleTracks.isNotEmpty()) {
                        val anyActive = tracks.subtitleTracks.any { it.active }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            SimpleTrackRow(
                                label = stringResource(R.string.label_off),
                                selected = !anyActive,
                                onClick = { onSelectLiveSubtitle("off", "off") },
                                testTag = "subtitle_track_off",
                            )
                            tracks.subtitleTracks.forEach { track ->
                                SimpleTrackRow(
                                    label = track.displayName,
                                    selected = track.active,
                                    onClick = {
                                        onSelectLiveSubtitle(
                                            track.index.toString(),
                                            track.language.ifBlank { track.label }.lowercase(),
                                        )
                                    },
                                    testTag = "subtitle_track_${track.index}",
                                )
                            }
                        }
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            PlayerTrackBridge.commonSubtitleOptions.forEach { opt ->
                                val selected = preferredSubtitleLang.equals(opt.code, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { onSelectPreferredSubtitle(opt.code) },
                                    label = { Text(opt.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                                        selectedLabelColor = Color.White,
                                    ),
                                    modifier = Modifier.testTag("pref_sub_${opt.code}"),
                                )
                            }
                        }
                    }
                }
            }

            if (tracks.audioTracks.isEmpty() && tracks.subtitleTracks.isEmpty()) {
                item(key = "cross_origin_hint") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.sheet_audio_cross_origin_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f).padding(end = 8.dp),
                            )
                            TextButton(
                                onClick = {
                                    onDismiss()
                                    onOpenStreamsSheet()
                                },
                                modifier = Modifier.testTag("switch_stream_from_audio_sheet"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Dns,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(stringResource(R.string.sheet_audio_switch_stream))
                            }
                        }
                    }
                }
            }

            item(key = "div_2") {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Simple 1-tap SPEED chips
            item(key = "speed_section") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(R.string.sheet_speed_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PlayerTrackBridge.speedOptions.forEach { speed ->
                            val label = if (speed == 1.0f) "1x" else "${speed}x"
                            val selected = kotlin.math.abs(selectedSpeed - speed) < 0.05f
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectSpeed(speed) },
                                label = { Text(label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                                    selectedLabelColor = Color.White,
                                ),
                                modifier = Modifier.testTag("speed_chip_$speed"),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleTrackRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.2.dp,
            if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            SelectionRadioCircle(selected = selected)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerEpisodesSheet(
    title: String,
    seasons: List<SeasonSummary>,
    selectedSeason: Int,
    activeSeason: Int,
    activeEpisode: Int,
    episodes: List<EpisodeItem>,
    isLoadingEpisodes: Boolean,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeSelected: (season: Int, episode: Int, totalInSeason: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 18.dp),
        ) {
            Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                Text(
                    text = stringResource(R.string.section_episodes),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (seasons.size > 1) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    seasons.forEach { season ->
                        val selected = season.seasonNumber == selectedSeason
                        FilterChip(
                            selected = selected,
                            onClick = { onSeasonSelected(season.seasonNumber) },
                            label = {
                                Text(
                                    text = season.name.ifBlank {
                                        stringResource(R.string.label_season_short, season.seasonNumber)
                                    },
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                            modifier = Modifier.testTag("sheet_season_${season.seasonNumber}"),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when {
                isLoadingEpisodes -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    }
                }
                episodes.isEmpty() -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp, horizontal = 20.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.label_no_episodes),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                    ) {
                        items(
                            count = episodes.size,
                            key = { idx -> "sheet_ep_${episodes[idx].seasonNumber}_${episodes[idx].episodeNumber}" },
                        ) { idx ->
                            val ep = episodes[idx]
                            val isPlayingNow = ep.seasonNumber == activeSeason && ep.episodeNumber == activeEpisode
                            PlayerEpisodeRow(
                                episode = ep,
                                isPlayingNow = isPlayingNow,
                                showDivider = idx < episodes.lastIndex,
                                onClick = {
                                    onEpisodeSelected(ep.seasonNumber, ep.episodeNumber, episodes.size)
                                    onDismiss()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlayerEpisodesSection(
    seasons: List<SeasonSummary>,
    selectedSeason: Int,
    activeSeason: Int,
    activeEpisode: Int,
    episodes: List<EpisodeItem>,
    isLoadingEpisodes: Boolean,
    fallbackEpisodeCount: Int,
    onSeasonSelected: (Int) -> Unit,
    onEpisodeSelected: (season: Int, episode: Int, totalInSeason: Int) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = stringResource(R.string.section_episodes),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )

        if (seasons.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                seasons.forEach { season ->
                    val selected = season.seasonNumber == selectedSeason
                    FilterChip(
                        selected = selected,
                        onClick = { onSeasonSelected(season.seasonNumber) },
                        label = {
                            Text(
                                text = season.name.ifBlank {
                                    stringResource(R.string.label_season_short, season.seasonNumber)
                                },
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                        ),
                        modifier = Modifier.testTag("player_season_${season.seasonNumber}"),
                    )
                }
            }
        }

        when {
            isLoadingEpisodes -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            episodes.isNotEmpty() -> {
                Column {
                    episodes.forEachIndexed { idx, ep ->
                        val isPlayingNow = ep.seasonNumber == activeSeason && ep.episodeNumber == activeEpisode
                        PlayerEpisodeRow(
                            episode = ep,
                            isPlayingNow = isPlayingNow,
                            showDivider = idx < episodes.lastIndex,
                            onClick = {
                                onEpisodeSelected(ep.seasonNumber, ep.episodeNumber, episodes.size)
                            },
                        )
                    }
                }
            }
            fallbackEpisodeCount > 0 -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    for (epNum in 1..fallbackEpisodeCount) {
                        val isPlayingNow = selectedSeason == activeSeason && epNum == activeEpisode
                        FilterChip(
                            selected = isPlayingNow,
                            onClick = { onEpisodeSelected(selectedSeason, epNum, fallbackEpisodeCount) },
                            label = { Text(stringResource(R.string.label_episode_short, epNum)) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = Color.White,
                            ),
                        )
                    }
                }
            }
            else -> {
                Text(
                    text = stringResource(R.string.label_no_episodes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun PlayerEpisodeRow(
    episode: EpisodeItem,
    isPlayingNow: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("player_ep_${episode.seasonNumber}_${episode.episodeNumber}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(114.dp)
                    .height(64.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (!episode.stillUrl.isNullOrBlank()) {
                    SubcomposeAsyncImage(
                        model = episode.stillUrl,
                        contentDescription = episode.name,
                        contentScale = ContentScale.Crop,
                        loading = {
                            DelayedNetflikPlaceholder(
                                modifier = Modifier.fillMaxSize(),
                                logoFraction = 0.34f,
                            )
                        },
                        error = {
                            NetflikImagePlaceholder(
                                modifier = Modifier.fillMaxSize(),
                                animated = false,
                                logoFraction = 0.34f,
                            )
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    NetflikImagePlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        animated = false,
                        logoFraction = 0.34f,
                    )
                }
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlayingNow) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.56f),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(17.dp),
                    )
                }
                if (isPlayingNow) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .height(2.5.dp)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "${episode.episodeNumber}. ${episode.name.ifBlank { "Episode ${episode.episodeNumber}" }}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isPlayingNow) FontWeight.Bold else FontWeight.Medium,
                        color = if (isPlayingNow) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                }
                if (episode.overview.isNotBlank()) {
                    Text(
                        text = episode.overview,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (isPlayingNow) {
                        Text(
                            text = stringResource(R.string.label_playing),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    if (episode.runtime != null && episode.runtime > 0) {
                        Text(
                            text = "${episode.runtime}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (showDivider) {
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                thickness = 0.5.dp,
            )
        }
    }
}

@Composable
private fun SelectionRadioCircle(selected: Boolean) {
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(CircleShape)
            .border(
                width = 2.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                shape = CircleShape,
            )
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}
