package com.example.tv

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.NetflikNavIcons
import com.example.ui.theme.LocalIsDarkTheme

private data class TvCapsuleTabItem(
    val tab: TvTab,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val tvCapsuleTabs = listOf(
    TvCapsuleTabItem(TvTab.LIVE, R.string.tv_nav_live, Icons.Rounded.LiveTv, "tv_nav_live"),
    TvCapsuleTabItem(TvTab.FAVORITES, R.string.tv_nav_favorites, Icons.Rounded.Star, "tv_nav_favorites"),
    TvCapsuleTabItem(TvTab.SETTINGS, R.string.tv_nav_settings, NetflikNavIcons.Settings, "tv_nav_settings"),
)

internal fun tvTabIcon(tab: TvTab): ImageVector = when (tab) {
    TvTab.LIVE -> Icons.Rounded.LiveTv
    TvTab.FAVORITES -> Icons.Rounded.Star
    TvTab.SETTINGS -> NetflikNavIcons.Settings
}

internal fun tvTabLabelRes(tab: TvTab): Int = when (tab) {
    TvTab.LIVE -> R.string.tv_nav_live
    TvTab.FAVORITES -> R.string.tv_nav_favorites
    TvTab.SETTINGS -> R.string.tv_nav_settings
}

private fun tvQuickActionTabFor(current: TvTab): TvTab = when (current) {
    TvTab.LIVE -> TvTab.FAVORITES
    TvTab.FAVORITES -> TvTab.LIVE
    TvTab.SETTINGS -> TvTab.LIVE
}

@Composable
fun TvFloatingNavBar(
    selectedTab: TvTab,
    collapsed: Boolean,
    onSelectTab: (TvTab) -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = LocalIsDarkTheme.current
    val surfaceColor = if (isDark) Color(0xFF1A1A1D) else Color.White
    val borderColor = if (isDark) Color(0xFF2E2E33) else Color(0xFFE2E2E2)
    val pillColor = if (isDark) Color(0xFF2C2C32) else Color(0xFFEDEDED)
    val inactiveColor = if (isDark) Color(0xFFE8E8EC) else Color(0xFF161616)
    val activeColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 20.dp)
            .height(66.dp),
    ) {
        AnimatedVisibility(
            visible = !collapsed,
            enter = fadeIn(tween(260)) + slideInVertically(tween(320)) { it / 2 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(240)) { it / 2 },
            modifier = Modifier.fillMaxSize(),
        ) {
            Surface(
                shape = RoundedCornerShape(33.dp),
                color = surfaceColor,
                border = BorderStroke(1.dp, borderColor),
                shadowElevation = 10.dp,
                modifier = Modifier.fillMaxSize(),
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                ) {
                    val tabCount = tvCapsuleTabs.size
                    val pillWidth = maxWidth / tabCount
                    val pillWidthPx = with(LocalDensity.current) { pillWidth.toPx() }
                    val selectedIndex = tvCapsuleTabs.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
                    val animatedOffsetPx by animateFloatAsState(
                        targetValue = pillWidthPx * selectedIndex,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "tv_nav_pill_offset_px",
                    )

                    Box(
                        modifier = Modifier
                            .graphicsLayer { translationX = animatedOffsetPx }
                            .width(pillWidth)
                            .height(56.dp)
                            .clip(RoundedCornerShape(28.dp))
                            .background(pillColor),
                    )

                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        tvCapsuleTabs.forEach { item ->
                            val isSelected = item.tab == selectedTab
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val pressScale by animateFloatAsState(
                                targetValue = if (isPressed) 0.94f else 1f,
                                animationSpec = tween(160),
                                label = "tv_nav_press_scale",
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (isSelected) activeColor else inactiveColor,
                                animationSpec = tween(250),
                                label = "tv_nav_fg_color",
                            )

                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .graphicsLayer {
                                        scaleX = pressScale
                                        scaleY = pressScale
                                    }
                                    .clip(RoundedCornerShape(28.dp))
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = null,
                                        onClick = { onSelectTab(item.tab) },
                                    )
                                    .testTag(item.testTag),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Icon(
                                        imageVector = item.icon,
                                        contentDescription = stringResource(item.labelRes),
                                        tint = fgColor,
                                        modifier = Modifier.size(23.dp),
                                    )
                                    Text(
                                        text = stringResource(item.labelRes),
                                        color = fgColor,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = collapsed,
            enter = fadeIn(tween(240)) + scaleIn(
                initialScale = 0.82f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.84f, animationSpec = tween(180)),
            modifier = Modifier.align(Alignment.BottomStart),
        ) {
            TvRoundNavButton(
                icon = tvTabIcon(selectedTab),
                tint = activeColor,
                surfaceColor = surfaceColor,
                borderColor = borderColor,
                contentDescription = stringResource(tvTabLabelRes(selectedTab)),
                onClick = onExpand,
                testTag = "tv_nav_expand_button",
            )
        }

        val quickTarget = tvQuickActionTabFor(selectedTab)
        AnimatedVisibility(
            visible = collapsed,
            enter = fadeIn(tween(240)) + scaleIn(
                initialScale = 0.82f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
            exit = fadeOut(tween(150)) + scaleOut(targetScale = 0.84f, animationSpec = tween(180)),
            modifier = Modifier.align(Alignment.BottomEnd),
        ) {
            TvRoundNavButton(
                icon = tvTabIcon(quickTarget),
                tint = inactiveColor,
                surfaceColor = surfaceColor,
                borderColor = borderColor,
                contentDescription = stringResource(tvTabLabelRes(quickTarget)),
                onClick = { onSelectTab(quickTarget) },
                testTag = "tv_nav_quick_${quickTarget.name.lowercase()}_button",
            )
        }
    }
}

@Composable
private fun TvRoundNavButton(
    icon: ImageVector,
    tint: Color,
    surfaceColor: Color,
    borderColor: Color,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = tween(160),
        label = "tv_round_press_scale",
    )

    Surface(
        shape = CircleShape,
        color = surfaceColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 10.dp,
        modifier = Modifier
            .size(60.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
