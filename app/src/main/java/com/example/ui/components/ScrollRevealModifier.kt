package com.example.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer

/**
 * Lightweight, GPU-only scroll reveal & edge fade modifier for LazyColumn items.
 * Reads [listState.layoutInfo] strictly inside the graphicsLayer draw phase with zero
 * lambda allocations and an identity fast-path so steady on-screen rows never trigger
 * offscreen alpha compositing layers.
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

        val visibleItems = layoutInfo.visibleItemsInfo
        var matchedTop = 0f
        var matchedSize = 0f
        var found = false
        for (i in visibleItems.indices) {
            val item = visibleItems[i]
            if (item.key == itemKey) {
                matchedTop = (item.offset - layoutInfo.viewportStartOffset).toFloat()
                matchedSize = item.size.toFloat()
                found = true
                break
            }
        }
        if (!found) return@graphicsLayer
        val itemBottom = matchedTop + matchedSize

        // Smooth bottom entry reveal (as item rises into view from bottom edge)
        val bottomZone = (viewportHeight * bottomRevealFraction).coerceAtLeast(1f)
        val bottomProgress = ((viewportHeight - matchedTop) / bottomZone).coerceIn(0f, 1f)
        val easedBottom = 1f - (1f - bottomProgress) * (1f - bottomProgress)

        // Smooth top exit blend (as item glides out toward top edge)
        val topZone = (viewportHeight * topFadeHeightFraction).coerceAtLeast(1f)
        val topProgress = (itemBottom / topZone).coerceIn(0f, 1f)
        val easedTop = topProgress * topProgress

        val combinedVisibility = if (easedBottom < easedTop) easedBottom else easedTop
        if (combinedVisibility >= 0.995f) {
            alpha = 1f
            translationY = 0f
            scaleX = 1f
            scaleY = 1f
            return@graphicsLayer
        }

        alpha = 0.34f + (0.66f * combinedVisibility)
        val bottomShift = (1f - easedBottom) * maxShiftPx
        val topShift = -(1f - easedTop) * (maxShiftPx * 0.45f)
        translationY = bottomShift + topShift

        val subtleScale = 0.968f + (0.032f * easedBottom)
        scaleX = subtleScale
        scaleY = subtleScale
    }
}
