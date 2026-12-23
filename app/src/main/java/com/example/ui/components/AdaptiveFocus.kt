package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Lightweight focus and mouse-hover feedback tailored for Android TV remotes (D-pad)
 * and Chromebooks (trackpad/mouse hover & keyboard Tab navigation).
 * Zero visual or battery overhead on touch-only phones when idle.
 */
@Composable
fun Modifier.netflikInteractiveFocus(
    shape: Shape = RoundedCornerShape(10.dp),
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    scaleOnFocus: Float = 1.04f,
    scaleOnHover: Float = 1.015f,
): Modifier {
    var isFocused by remember { mutableStateOf(false) }
    val isHovered by interactionSource.collectIsHoveredAsState()

    val targetScale = when {
        isFocused -> scaleOnFocus
        isHovered -> scaleOnHover
        else -> 1f
    }
    val animatedScale by animateFloatAsState(
        targetValue = targetScale,
        animationSpec = tween(durationMillis = 130, easing = FastOutSlowInEasing),
        label = "adaptive_focus_scale",
    )

    val borderModifier = when {
        isFocused -> Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape)
        isHovered -> Modifier.border(1.dp, MaterialTheme.colorScheme.onBackground.copy(alpha = 0.28f), shape)
        else -> Modifier
    }

    return this
        .graphicsLayer {
            if (animatedScale != 1f) {
                scaleX = animatedScale
                scaleY = animatedScale
            }
        }
        .then(borderModifier)
        .onFocusChanged { isFocused = it.isFocused }
        .hoverable(interactionSource = interactionSource)
}
