package com.example.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Lightweight, GPU-only scroll reveal & edge fade modifier for LazyColumn items.
 * Reads [listState.layoutInfo] strictly inside the graphicsLayer draw phase so scrolling
 * causes zero extra recompositions and negligible battery overhead.
 *
 * - Scrolling down: items entering from the bottom softly glide up and fade in;
 *   items exiting past the top gently fade out and lift upward.
 * - Scrolling up: symmetrical reverse transition.
 */
fun Modifier.scrollRevealItem(
    listState: LazyListState,
    itemKey: Any,
    enabled: Boolean,
    topFadeHeightFraction: Float = 0.16f,
    bottomRevealFraction: Float = 0.20f,
    maxShiftPx: Float = 28f,
): Modifier {
    if (!enabled) return this
    return this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val viewportHeight = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).toFloat()
        if (viewportHeight <= 0f) return@graphicsLayer

        val info = layoutInfo.visibleItemsInfo.firstOrNull { it.key == itemKey } ?: return@graphicsLayer
        val itemTop = (info.offset - layoutInfo.viewportStartOffset).toFloat()
        val itemBottom = itemTop + info.size.toFloat()

        // Smooth bottom entry reveal (as item rises into view from bottom edge)
        val bottomZone = (viewportHeight * bottomRevealFraction).coerceAtLeast(1f)
        val bottomProgress = ((viewportHeight - itemTop) / bottomZone).coerceIn(0f, 1f)
        val easedBottom = 1f - (1f - bottomProgress) * (1f - bottomProgress)

        // Smooth top exit blend (as item glides out toward top edge)
        val topZone = (viewportHeight * topFadeHeightFraction).coerceAtLeast(1f)
        val topProgress = (itemBottom / topZone).coerceIn(0f, 1f)
        val easedTop = topProgress * topProgress

        val combinedVisibility = minOf(easedBottom, easedTop)
        alpha = 0.34f + (0.66f * combinedVisibility)

        val bottomShift = (1f - easedBottom) * maxShiftPx
        val topShift = -(1f - easedTop) * (maxShiftPx * 0.45f)
        translationY = bottomShift + topShift

        val subtleScale = 0.968f + (0.032f * easedBottom)
        scaleX = subtleScale
        scaleY = subtleScale
    }
}
