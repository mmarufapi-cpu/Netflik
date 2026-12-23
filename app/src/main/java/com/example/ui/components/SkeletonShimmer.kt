package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsLowEndDevice
import kotlinx.coroutines.delay

/**
 * Shared shimmer alpha clock so skeleton screens run a single GPU animation instead of 15–25
 * parallel infinite transitions (dramatically lower heat & battery draw with identical visuals).
 */
private val LocalSharedShimmerAlpha = compositionLocalOf<Float?> { null }

@Composable
private fun ProvideSharedShimmerClock(content: @Composable () -> Unit) {
    val isDark = LocalIsDarkTheme.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isResumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> isResumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isLowEnd = LocalIsLowEndDevice.current
    val staticAlpha = if (isDark) 0.65f else 0.78f
    val pulse = if (isResumed && !isLowEnd) {
        val transition = rememberInfiniteTransition(label = "shared_shimmer")
        val value by transition.animateFloat(
            initialValue = if (isDark) 0.44f else 0.56f,
            targetValue = if (isDark) 0.88f else 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "shared_shimmer_alpha",
        )
        value
    } else {
        staticAlpha
    }

    CompositionLocalProvider(LocalSharedShimmerAlpha provides pulse, content = content)
}

/**
 * Lightweight, GPU-composited skeleton shimmer pulse that reuses [LocalSharedShimmerAlpha]
 * when available and pauses automatically when the app is backgrounded.
 */
fun Modifier.shimmerEffect(): Modifier = composed {
    val isDark = LocalIsDarkTheme.current
    val base = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        Color(0xFFE6E6EC)
    }
    val sharedAlpha = LocalSharedShimmerAlpha.current
    val resolvedAlpha = if (sharedAlpha != null) {
        sharedAlpha
    } else {
        val lifecycleOwner = LocalLifecycleOwner.current
        var isResumed by remember {
            mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                isResumed = when (event) {
                    Lifecycle.Event.ON_RESUME -> true
                    Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                    else -> isResumed
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
        val isLowEnd = LocalIsLowEndDevice.current
        if (isResumed && !isLowEnd) {
            val transition = rememberInfiniteTransition(label = "shimmer")
            val pulse by transition.animateFloat(
                initialValue = if (isDark) 0.44f else 0.56f,
                targetValue = if (isDark) 0.88f else 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1050, easing = FastOutSlowInEasing),
                    repeatMode = RepeatMode.Reverse,
                ),
                label = "shimmer_alpha",
            )
            pulse
        } else {
            if (isDark) 0.65f else 0.78f
        }
    }
    graphicsLayer { alpha = resolvedAlpha }
        .background(base)
}

/**
 * Theme-aware Netflik logo placeholder used ONLY when an image is genuinely slow to load
 * or fails / is unavailable.
 */
@Composable
fun NetflikImagePlaceholder(
    modifier: Modifier = Modifier,
    animated: Boolean = true,
    logoFraction: Float = 0.34f,
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = if (isDark) Color(0xFF1A1A20) else Color(0xFFECECF2)
    val logoAlpha = if (isDark) 0.38f else 0.30f

    BoxWithConstraints(
        modifier = modifier.background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        if (animated) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .shimmerEffect(),
            )
        }
        val minDim = minOf(maxWidth, maxHeight)
        val logoSize = (minDim * logoFraction).coerceIn(18.dp, 54.dp)
        Image(
            painter = painterResource(id = R.drawable.logo_netflik_n),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier
                .size(logoSize)
                .alpha(logoAlpha),
        )
    }
}

/**
 * Shows the theme-aware Netflik logo shimmer ONLY if loading persists beyond [delayMillis],
 * so cached or fast-loading images appear cleanly with zero unnecessary fallback flash.
 */
@Composable
fun DelayedNetflikPlaceholder(
    modifier: Modifier = Modifier,
    delayMillis: Long = 160L,
    logoFraction: Float = 0.32f,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(delayMillis)
        visible = true
    }
    if (visible) {
        NetflikImagePlaceholder(
            modifier = modifier,
            animated = true,
            logoFraction = logoFraction,
        )
    } else {
        Box(modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerLow))
    }
}

@Composable
fun HomeSkeletonView(modifier: Modifier = Modifier) {
    ProvideSharedShimmerClock {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            val visibleCols = when {
                maxWidth >= 840.dp -> 6
                maxWidth >= 600.dp -> 4
                else -> 3
            }
            val gap = 10.dp
            val sidePad = 18.dp
            val cardWidth = ((maxWidth - sidePad * 2 - gap * (visibleCols - 1)) / visibleCols)
                .coerceAtLeast(88.dp)
            val heroHeight = if (maxWidth > maxHeight) (maxHeight * 0.72f).coerceIn(220.dp, 420.dp) else 440.dp

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 128.dp),
                userScrollEnabled = true,
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item(key = "skeleton_hero") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(heroHeight),
                    ) {
                        NetflikImagePlaceholder(
                            modifier = Modifier.fillMaxSize(),
                            animated = true,
                            logoFraction = 0.16f,
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(210.dp)
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .shimmerEffect(),
                            )
                            Box(
                                modifier = Modifier
                                    .width(120.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .shimmerEffect(),
                            )
                            Box(
                                modifier = Modifier
                                    .width(156.dp)
                                    .height(42.dp)
                                    .clip(RoundedCornerShape(21.dp))
                                    .shimmerEffect(),
                            )
                        }
                    }
                }

                items(4, key = { "skeleton_row_$it" }) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = sidePad),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(148.dp)
                                    .height(20.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .shimmerEffect(),
                            )
                            Box(
                                modifier = Modifier
                                    .width(64.dp)
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .shimmerEffect(),
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = sidePad),
                            horizontalArrangement = Arrangement.spacedBy(gap),
                        ) {
                            items(visibleCols) {
                                NetflikImagePlaceholder(
                                    modifier = Modifier
                                        .width(cardWidth)
                                        .aspectRatio(2f / 3f)
                                        .clip(RoundedCornerShape(10.dp)),
                                    animated = true,
                                    logoFraction = 0.28f,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SearchSkeletonView(modifier: Modifier = Modifier) {
    ProvideSharedShimmerClock {
        Column(
            modifier = modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(88.dp)
                    .height(14.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .shimmerEffect(),
            )
            repeat(4) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(3) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(2f / 3f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .shimmerEffect(),
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(12.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .shimmerEffect(),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DetailSkeletonView(modifier: Modifier = Modifier) {
    ProvideSharedShimmerClock {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .shimmerEffect(),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.72f)
                        .height(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .shimmerEffect(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.48f)
                        .height(16.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .shimmerEffect(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .weight(1.35f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .shimmerEffect(),
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .clip(RoundedCornerShape(25.dp))
                            .shimmerEffect(),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(if (idx == 2) 0.6f else 1f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .shimmerEffect(),
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    repeat(4) {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(CircleShape)
                                .shimmerEffect(),
                        )
                    }
                }
            }
        }
    }
}
