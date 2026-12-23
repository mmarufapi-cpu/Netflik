package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalIsLowEndDevice
import com.example.ui.theme.NetflikBlack
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Theme-aware splash screen where the Netflik / Netflik TV wordmark unfolds
 * from beside the red folded "N" logo. Adapts background and wordmark colors
 * strictly to the user's active Light / Dark / System theme.
 */
@Composable
fun NetflikSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    isTvMode: Boolean = false,
    onMidpoint: (() -> Unit)? = null,
) {
    val isDark = LocalIsDarkTheme.current
    val bgColor = if (isDark) NetflikBlack else Color.White
    val wordmarkRes = when {
        isTvMode && isDark -> R.drawable.logo_netflik_tv
        isTvMode && !isDark -> R.drawable.logo_netflik_tv_light
        isDark -> R.drawable.logo_netflik_wordmark
        else -> R.drawable.logo_netflik_wordmark_light
    }

    val isLowEnd = LocalIsLowEndDevice.current
    val nScale = remember { Animatable(if (isTvMode && !isLowEnd) 0.88f else 1f) }
    val nAlpha = remember { Animatable(if (isTvMode && !isLowEnd) 0.8f else 1f) }
    val wordmarkReveal = remember { Animatable(if (isLowEnd) 1f else 0f) }
    val zoomExit = remember { Animatable(1f) }
    val splashAlpha = remember { Animatable(1f) }

    LaunchedEffect(isTvMode, isLowEnd) {
        if (isLowEnd) {
            delay(80)
            onMidpoint?.invoke()
            delay(90)
            splashAlpha.animateTo(0f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
            onFinished()
            return@LaunchedEffect
        }
        if (isTvMode) {
            launch {
                nAlpha.animateTo(1f, tween(durationMillis = 160))
            }
            launch {
                nScale.animateTo(1.0f, tween(durationMillis = 220, easing = FastOutSlowInEasing))
            }
            delay(140)
        } else {
            // Brief frame settle so the OS launch drawable hands off seamlessly
            delay(90)
        }

        wordmarkReveal.animateTo(1f, tween(durationMillis = 320, easing = FastOutSlowInEasing))

        // Switch underlying mode behind the solid splash right at full reveal
        onMidpoint?.invoke()

        delay(if (isTvMode) 180 else 150)

        launch {
            zoomExit.animateTo(1.18f, tween(durationMillis = 260, easing = FastOutSlowInEasing))
        }
        splashAlpha.animateTo(0f, tween(durationMillis = 240, easing = FastOutSlowInEasing))
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = splashAlpha.value }
            .background(bgColor)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = {
                    onMidpoint?.invoke()
                    onFinished()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .graphicsLayer {
                    val combinedScale = nScale.value * zoomExit.value
                    scaleX = combinedScale
                    scaleY = combinedScale
                },
        ) {
            Image(
                painter = painterResource(id = R.drawable.logo_netflik_n),
                contentDescription = if (isTvMode) "Netflik TV" else "Netflik",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(92.dp)
                    .width(72.dp)
                    .alpha(nAlpha.value),
            )

            Box(
                modifier = Modifier
                    .widthIn(max = if (isTvMode) 220.dp else 200.dp)
                    .clipToBounds()
                    .graphicsLayer {
                        val p = wordmarkReveal.value
                        alpha = p
                        translationX = -32f * (1f - p)
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                if (wordmarkReveal.value > 0.01f) {
                    Image(
                        painter = painterResource(id = wordmarkRes),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .padding(start = 10.dp)
                            .width(((if (isTvMode) 196f else 172f) * wordmarkReveal.value).dp)
                            .height(if (isTvMode) 52.dp else 48.dp),
                    )
                }
            }
        }
    }
}
