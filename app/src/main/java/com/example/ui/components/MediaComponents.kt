package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.example.R
import com.example.data.MediaItem
import com.example.data.WatchHistoryEntry
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsLowEndDevice

const val TMDB_API_SETTINGS_URL = "https://www.themoviedb.org/settings/api"

private fun copyTokenToClipboard(context: Context, token: String) {
    val clean = token.trim()
    if (clean.isEmpty()) return
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("TMDB Token", clean))
    Toast.makeText(context, context.getString(R.string.token_copied_toast), Toast.LENGTH_SHORT).show()
}

fun openTmdbTokenPage(context: Context) {
    runCatching {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TMDB_API_SETTINGS_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}

@Composable
fun NetflikWordmark(
    modifier: Modifier = Modifier,
    heightDp: Int = 26,
    onDarkSurface: Boolean = true,
) {
    val useDarkAsset = onDarkSurface || LocalIsDarkTheme.current
    Image(
        painter = painterResource(
            id = if (useDarkAsset) R.drawable.logo_netflik_wordmark else R.drawable.logo_netflik_wordmark_light
        ),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = modifier.height(heightDp.dp),
    )
}

@Composable
fun NetflikLockup(
    modifier: Modifier = Modifier,
    heightDp: Int = 34,
) {
    val isDark = LocalIsDarkTheme.current
    Image(
        painter = painterResource(
            id = if (isDark) R.drawable.logo_netflik_lockup else R.drawable.logo_netflik_lockup_light
        ),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = modifier.height(heightDp.dp),
    )
}

@Composable
fun NetflikCornerBadge(
    modifier: Modifier = Modifier,
    heightDp: Int = 15,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.Black.copy(alpha = 0.42f))
            .padding(horizontal = 3.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(id = R.drawable.logo_netflik_n),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(heightDp.dp),
        )
    }
}

@Composable
fun RatingBadge(
    rating: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = Color.Black.copy(alpha = 0.72f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Star,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(12.dp),
            )
            Text(
                text = rating,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
            )
        }
    }
}

@Composable
fun MediaTypeBadge(
    isMovie: Boolean,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = Color.White,
    ) {
        Text(
            text = if (isMovie) "Movie" else "Series",
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF141414),
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

/**
 * Responsive portrait poster card (2:3 aspect ratio, 10dp radius)
 */
@Composable
fun MediaPosterCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showTypeBadge: Boolean = false,
    cardWidth: Dp = 108.dp,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.95f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "poster_press",
    )
    Box(
        modifier = modifier
            .width(cardWidth)
            .aspectRatio(2f / 3f)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(10.dp),
                interactionSource = interactionSource,
                scaleOnFocus = 1.045f,
                scaleOnHover = 1.02f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            )
            .testTag("media_card_${item.mediaType}_${item.id}"),
    ) {
        val context = LocalContext.current
        val primaryUrl = item.posterUrl ?: item.backdropUrl
        val fallbackUrl = item.backdropUrl?.takeIf { it != primaryUrl }
        var activeUrl by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl) }
        var loadFailed by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl.isNullOrBlank()) }
        var isLoading by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(!primaryUrl.isNullOrBlank()) }
        if (!activeUrl.isNullOrBlank() && !loadFailed) {
            if (isLoading) {
                DelayedNetflikPlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    logoFraction = 0.30f,
                )
            }
            val isLowEnd = LocalIsLowEndDevice.current
            AsyncImage(
                model = remember(context, activeUrl, isLowEnd) {
                    ImageRequest.Builder(context)
                        .data(activeUrl)
                        .precision(Precision.INEXACT)
                        .crossfade(if (isLowEnd) 0 else 140)
                        .build()
                },
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                onLoading = { isLoading = true },
                onSuccess = { isLoading = false },
                onError = {
                    if (activeUrl != fallbackUrl && !fallbackUrl.isNullOrBlank()) {
                        activeUrl = fallbackUrl
                        isLoading = true
                    } else {
                        isLoading = false
                        loadFailed = true
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            NetflikImagePlaceholder(
                modifier = Modifier.fillMaxSize(),
                animated = false,
                logoFraction = 0.32f,
            )
        }

        NetflikCornerBadge(
            heightDp = 14,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(6.dp),
        )

        if (showTypeBadge) {
            val badgeLabel = when {
                item.voteAverage > 0.0 -> "★ ${item.formattedRating}"
                item.year.isNotEmpty() -> item.year
                else -> null
            }
            if (badgeLabel != null) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun MediaGridCard(
    item: MediaItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeText: String? = null,
    showMetaLine: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "grid_press",
    )
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(12.dp),
                interactionSource = interactionSource,
                scaleOnFocus = 1.035f,
                scaleOnHover = 1.015f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            )
            .testTag("grid_card_${item.mediaType}_${item.id}"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            val context = LocalContext.current
            val primaryUrl = item.posterUrl ?: item.backdropUrl
            val fallbackUrl = item.backdropUrl?.takeIf { it != primaryUrl }
            var activeUrl by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl) }
            var loadFailed by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl.isNullOrBlank()) }
            var isLoading by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(!primaryUrl.isNullOrBlank()) }
            if (!activeUrl.isNullOrBlank() && !loadFailed) {
                if (isLoading) {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoFraction = 0.30f,
                    )
                }
                val isLowEnd = LocalIsLowEndDevice.current
                AsyncImage(
                    model = remember(context, activeUrl, isLowEnd) {
                        ImageRequest.Builder(context)
                            .data(activeUrl)
                            .precision(Precision.INEXACT)
                            .crossfade(if (isLowEnd) 0 else 140)
                            .build()
                    },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoading = true },
                    onSuccess = { isLoading = false },
                    onError = {
                        if (activeUrl != fallbackUrl && !fallbackUrl.isNullOrBlank()) {
                            activeUrl = fallbackUrl
                            isLoading = true
                        } else {
                            isLoading = false
                            loadFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                NetflikImagePlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    animated = false,
                    logoFraction = 0.32f,
                )
            }

            NetflikCornerBadge(
                heightDp = 15,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(7.dp),
            )

            if (!badgeText.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp),
                ) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (showMetaLine) {
            val meta = listOfNotNull(
                item.formattedRating.takeIf { item.voteAverage > 0.0 }?.let { "★ $it" },
                item.year.takeIf { it.isNotEmpty() },
            ).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun ContinueWatchingCard(
    entry: WatchHistoryEntry,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
    cardWidth: Dp = 200.dp,
) {
    val item = entry.item
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.96f else 1f,
        animationSpec = tween(durationMillis = 120, easing = FastOutSlowInEasing),
        label = "cw_press",
    )
    Card(
        modifier = modifier
            .width(cardWidth)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(12.dp))
            .netflikInteractiveFocus(
                shape = RoundedCornerShape(12.dp),
                interactionSource = interactionSource,
                scaleOnFocus = 1.035f,
                scaleOnHover = 1.015f,
            )
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onPlayClick,
            )
            .testTag("history_card_${item.mediaType}_${item.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
        ) {
            val context = LocalContext.current
            val primaryUrl = item.backdropUrl ?: item.posterUrl
            val fallbackUrl = item.posterUrl?.takeIf { it != primaryUrl }
            var activeUrl by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl) }
            var loadFailed by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(primaryUrl.isNullOrBlank()) }
            var isLoading by remember(item.uniqueKey, primaryUrl, fallbackUrl) { mutableStateOf(!primaryUrl.isNullOrBlank()) }
            if (!activeUrl.isNullOrBlank() && !loadFailed) {
                if (isLoading) {
                    DelayedNetflikPlaceholder(
                        modifier = Modifier.fillMaxSize(),
                        logoFraction = 0.30f,
                    )
                }
                val isLowEnd = LocalIsLowEndDevice.current
                AsyncImage(
                    model = remember(context, activeUrl, isLowEnd) {
                        ImageRequest.Builder(context)
                            .data(activeUrl)
                            .precision(Precision.INEXACT)
                            .crossfade(if (isLowEnd) 0 else 140)
                            .build()
                    },
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    onLoading = { isLoading = true },
                    onSuccess = { isLoading = false },
                    onError = {
                        if (activeUrl != fallbackUrl && !fallbackUrl.isNullOrBlank()) {
                            activeUrl = fallbackUrl
                            isLoading = true
                        } else {
                            isLoading = false
                            loadFailed = true
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                NetflikImagePlaceholder(
                    modifier = Modifier.fillMaxSize(),
                    animated = false,
                    logoFraction = 0.32f,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                        )
                    )
            )
            NetflikCornerBadge(
                heightDp = 14,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp),
            )
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .size(38.dp)
                    .align(Alignment.Center),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(R.string.action_watch_now),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(8.dp),
                )
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(10.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (item.isMovie) {
                        "Resume movie"
                    } else {
                        "S${entry.season} · E${entry.episode}"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFE0E0E0),
                )
            }
        }
    }
}

@Composable
fun MediaSectionRow(
    title: String,
    items: List<MediaItem>,
    onItemClick: (MediaItem) -> Unit,
    modifier: Modifier = Modifier,
    onViewMore: (() -> Unit)? = null,
    showTypeBadge: Boolean = false,
) {
    if (items.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (onViewMore != null) {
                Text(
                    text = stringResource(R.string.action_view_more),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onViewMore)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        // Dynamically size cards to fit exactly 3 full posters on phones (4 on foldables, 6 on tablets)
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val visibleCols = when {
                maxWidth >= 840.dp -> 6
                maxWidth >= 600.dp -> 4
                else -> 3
            }
            val sidePad = 18.dp
            val gap = 10.dp
            val cardWidth = ((maxWidth - sidePad * 2 - gap * (visibleCols - 1)) / visibleCols)
                .coerceAtLeast(88.dp)
            val rowState = rememberLazyListState()
            val flingBehavior = rememberSnapFlingBehavior(lazyListState = rowState)

            LazyRow(
                state = rowState,
                flingBehavior = flingBehavior,
                contentPadding = PaddingValues(horizontal = sidePad),
                horizontalArrangement = Arrangement.spacedBy(gap),
                modifier = Modifier.focusGroup(),
            ) {
                itemsIndexed(
                    items = items,
                    key = { _, item -> item.uniqueKey },
                    contentType = { _, _ -> "poster_card" },
                ) { index, item ->
                    Box(
                        modifier = Modifier.onPreviewKeyEvent { event ->
                            if (event.type == KeyEventType.KeyDown) {
                                when {
                                    event.key == Key.DirectionRight && index == items.lastIndex -> true
                                    event.key == Key.DirectionLeft && index == 0 -> true
                                    else -> false
                                }
                            } else {
                                false
                            }
                        },
                    ) {
                        MediaPosterCard(
                            item = item,
                            onClick = { onItemClick(item) },
                            showTypeBadge = showTypeBadge,
                            cardWidth = cardWidth,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun TokenMissingState(
    onRetry: () -> Unit,
    onOpenTokenDialog: () -> Unit = {},
    modifier: Modifier = Modifier,
    onSaveToken: ((String) -> Unit)? = null,
    isSaving: Boolean = false,
    tokenError: String? = null,
) {
    val context = LocalContext.current
    var tokenInput by remember { mutableStateOf("") }
    var showToken by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.token_missing_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = stringResource(R.string.token_missing_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(modifier = Modifier.height(2.dp))

            if (onSaveToken != null) {
                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text(stringResource(R.string.token_input_label)) },
                    placeholder = { Text(stringResource(R.string.token_input_placeholder)) },
                    singleLine = true,
                    visualTransformation = if (showToken) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        var copied by remember { mutableStateOf(false) }
                        LaunchedEffect(copied) {
                            if (copied) {
                                delay(1500)
                                copied = false
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (tokenInput.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        copyTokenToClipboard(context, tokenInput)
                                        copied = true
                                    },
                                    modifier = Modifier.testTag("inline_copy_token_button"),
                                ) {
                                    Icon(
                                        imageVector = if (copied) {
                                            Icons.Rounded.Check
                                        } else {
                                            Icons.Rounded.ContentCopy
                                        },
                                        contentDescription = stringResource(R.string.token_copy_cd),
                                        tint = if (copied) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showToken = !showToken },
                                modifier = Modifier.testTag("toggle_token_visibility_button"),
                            ) {
                                Icon(
                                    imageVector = if (showToken) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = stringResource(R.string.token_toggle_visibility_cd),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                    isError = !tokenError.isNullOrBlank(),
                    supportingText = if (!tokenError.isNullOrBlank()) {
                        { Text(tokenError) }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inline_token_input"),
                )

                Button(
                    onClick = { onSaveToken(tokenInput) },
                    enabled = !isSaving && tokenInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("inline_save_token_button"),
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            color = MaterialTheme.colorScheme.onPrimary,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.token_save_action),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            } else {
                Button(
                    onClick = onOpenTokenDialog,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_token_dialog_button"),
                ) {
                    Text(
                        text = stringResource(R.string.token_save_action),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            TextButton(
                onClick = { openTmdbTokenPage(context) },
                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp),
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .testTag("get_free_token_button"),
            ) {
                Text(
                    text = stringResource(R.string.token_get_action),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
    }
}

@Composable
fun TmdbTokenDialog(
    currentCustomToken: String,
    hasDefaultToken: Boolean,
    isSaving: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
) {
    val context = LocalContext.current
    var input by remember(currentCustomToken) { mutableStateOf(currentCustomToken) }
    var showToken by remember { mutableStateOf(false) }

    val statusText = when {
        currentCustomToken.isNotBlank() -> stringResource(R.string.token_status_saved)
        hasDefaultToken -> stringResource(R.string.token_status_default)
        else -> stringResource(R.string.token_status_missing)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        title = {
            Text(
                text = stringResource(R.string.token_settings_title),
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.token_settings_description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (currentCustomToken.isNotBlank() || hasDefaultToken) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.primary
                    },
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.token_input_label)) },
                    placeholder = { Text(stringResource(R.string.token_input_placeholder)) },
                    singleLine = true,
                    visualTransformation = if (showToken) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailingIcon = {
                        var copied by remember { mutableStateOf(false) }
                        LaunchedEffect(copied) {
                            if (copied) {
                                delay(1500)
                                copied = false
                            }
                        }
                        val tokenToCopy = input.ifBlank { currentCustomToken }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (tokenToCopy.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        copyTokenToClipboard(context, tokenToCopy)
                                        copied = true
                                    },
                                    modifier = Modifier.testTag("dialog_copy_token_button"),
                                ) {
                                    Icon(
                                        imageVector = if (copied) {
                                            Icons.Rounded.Check
                                        } else {
                                            Icons.Rounded.ContentCopy
                                        },
                                        contentDescription = stringResource(R.string.token_copy_cd),
                                        tint = if (copied) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = { showToken = !showToken },
                                modifier = Modifier.testTag("dialog_toggle_token_visibility"),
                            ) {
                                Icon(
                                    imageVector = if (showToken) {
                                        Icons.Rounded.VisibilityOff
                                    } else {
                                        Icons.Rounded.Visibility
                                    },
                                    contentDescription = stringResource(R.string.token_toggle_visibility_cd),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    },
                    isError = !errorMessage.isNullOrBlank(),
                    supportingText = if (!errorMessage.isNullOrBlank()) {
                        { Text(errorMessage) }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.onBackground,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dialog_token_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = { openTmdbTokenPage(context) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("dialog_get_free_token_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.token_get_action),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textDecoration = TextDecoration.Underline,
                        )
                    }
                    if (currentCustomToken.isNotBlank()) {
                        TextButton(
                            onClick = onClear,
                            enabled = !isSaving,
                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("dialog_clear_token_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.token_clear_action),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(input) },
                enabled = !isSaving && input.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("dialog_save_token_button"),
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(stringResource(R.string.token_save_action), fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isSaving,
                modifier = Modifier.testTag("dialog_cancel_token_button"),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp),
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onRetry,
            shape = RoundedCornerShape(24.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.testTag("retry_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.action_retry))
        }
    }
}

@Composable
fun EmptyStateView(
    title: String,
    subtitle: String,
    icon: ImageVector = Icons.Rounded.Bookmark,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.size(68.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(18.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun LoadingCenter(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
    }
}
