package com.example.ui.components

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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.MainTab
import com.example.ui.theme.LocalIsDarkTheme
import kotlin.math.abs

/**
 * Exact icon vectors matching the attached Netflik floating capsule navigation code.
 */
object NetflikNavIcons {
    val Home: ImageVector by lazy {
        buildEvenOddIcon(
            name = "netflik_nav_home",
            pathData = "M12 3l9 7.6V20a1 1 0 01-1 1h-5v-6h-6v6H4a1 1 0 01-1-1v-9.4z",
        )
    }

    val Search: ImageVector by lazy {
        buildEvenOddIcon(
            name = "netflik_nav_search",
            pathData = "M10.5 2.5a8 8 0 016.3 12.9l4.4 4.4-1.9 1.9-4.4-4.4A8 8 0 1110.5 2.5zm0 2.7a5.3 5.3 0 100 10.6 5.3 5.3 0 000-10.6z",
        )
    }

    val SearchStroke: ImageVector by lazy {
        ImageVector.Builder(
            name = "netflik_nav_search_stroke",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(
                    "M10.5 4a6.5 6.5 0 1 0 0 13a6.5 6.5 0 1 0 0 -13Z"
                ).toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
            )
            addPath(
                pathData = PathParser().parsePathString("M20 20l-4.8-4.8").toNodes(),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
            )
        }.build()
    }

    val Library: ImageVector by lazy {
        buildEvenOddIcon(
            name = "netflik_nav_library",
            pathData = "M7 2h10v2H7zM5 5.5h14v2H5zM4 9h16a1 1 0 011 1v10a1 1 0 01-1 1H4a1 1 0 01-1-1V10a1 1 0 011-1z",
        )
    }

    val Settings: ImageVector by lazy {
        buildEvenOddIcon(
            name = "netflik_nav_settings",
            pathData = "M3 5.5h9.2a2.8 2.8 0 015.6 0H21v2h-3.2a2.8 2.8 0 01-5.6 0H3zM3 16.5h3.2a2.8 2.8 0 015.6 0H21v2h-9.2a2.8 2.8 0 01-5.6 0H3z",
        )
    }

    private fun buildEvenOddIcon(name: String, pathData: String): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply {
            addPath(
                pathData = PathParser().parsePathString(pathData).toNodes(),
                pathFillType = PathFillType.EvenOdd,
                fill = SolidColor(Color.White),
            )
        }.build()
    }

    fun iconFor(tab: MainTab): ImageVector = when (tab) {
        MainTab.HOME -> Home
        MainTab.SEARCH -> Search
        MainTab.WATCHLIST -> Library
        MainTab.SETTINGS -> Settings
    }
}

@Stable
class CollapsibleNavState {
    var collapsed by mutableStateOf(false)
        private set

    private var cumulativeScrollY by mutableFloatStateOf(0f)

    fun expand() {
        collapsed = false
    }

    fun reset() {
        cumulativeScrollY = 0f
        collapsed = false
    }

    val nestedScrollConnection = object : NestedScrollConnection {
        override fun onPostScroll(
            consumed: Offset,
            available: Offset,
            source: NestedScrollSource,
        ): Offset {
            val dy = -consumed.y // positive when scrolling DOWN content
            if (abs(dy) < 8f) return Offset.Zero

            cumulativeScrollY = (cumulativeScrollY + dy).coerceAtLeast(0f)
            val wantCollapsed = dy > 0f && cumulativeScrollY > 40f
            if (wantCollapsed != collapsed) {
                collapsed = wantCollapsed
            }
            return Offset.Zero
        }
    }
}

@Composable
fun rememberCollapsibleNavState(): CollapsibleNavState {
    return remember { CollapsibleNavState() }
}

private data class CapsuleTabItem(
    val tab: MainTab,
    val labelRes: Int,
    val icon: ImageVector,
    val testTag: String,
)

private val capsuleTabs = listOf(
    CapsuleTabItem(MainTab.HOME, R.string.nav_home, NetflikNavIcons.Home, "nav_home"),
    CapsuleTabItem(MainTab.SEARCH, R.string.nav_search, NetflikNavIcons.Search, "nav_search"),
    CapsuleTabItem(MainTab.WATCHLIST, R.string.nav_library, NetflikNavIcons.Library, "nav_library"),
    CapsuleTabItem(MainTab.SETTINGS, R.string.nav_settings, NetflikNavIcons.Settings, "nav_settings"),
)

private fun quickActionTabFor(current: MainTab): MainTab = when (current) {
    MainTab.HOME -> MainTab.SEARCH
    MainTab.SEARCH -> MainTab.HOME
    MainTab.WATCHLIST -> MainTab.SEARCH
    MainTab.SETTINGS -> MainTab.HOME
}

private fun labelResFor(tab: MainTab): Int = when (tab) {
    MainTab.HOME -> R.string.nav_home
    MainTab.SEARCH -> R.string.nav_search
    MainTab.WATCHLIST -> R.string.nav_library
    MainTab.SETTINGS -> R.string.nav_settings
}

/**
 * Floating capsule navigation bar matching the attached Netflik floating capsule behavior:
 * - Capsule: 16dp side margin, 20dp bottom margin (+ nav bar inset), 66dp height, 33dp radius
 * - Sliding active pill with spring overshoot
 * - Collapses on scroll down past 40px into two 60dp round buttons:
 *   left = current tab (tap to expand full bar),
 *   right = most useful quick destination for the current tab (never duplicating the active tab).
 */
@Composable
fun NetflikFloatingNavBar(
    selectedTab: MainTab,
    collapsed: Boolean,
    onSelectTab: (MainTab) -> Unit,
    onExpand: () -> Unit,
    onQuickNavigate: (MainTab) -> Unit = onSelectTab,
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
        // Expanded floating capsule bar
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
                    val tabCount = capsuleTabs.size
                    val pillWidth = maxWidth / tabCount
                    val pillWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) { pillWidth.toPx() }
                    val selectedIndex = capsuleTabs.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
                    val animatedOffsetPx by animateFloatAsState(
                        targetValue = pillWidthPx * selectedIndex,
                        animationSpec = spring(
                            dampingRatio = 0.72f,
                            stiffness = Spring.StiffnessMediumLow,
                        ),
                        label = "nav_pill_offset_px",
                    )

                    // Sliding active pill animated strictly on the GPU render thread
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
                        capsuleTabs.forEach { item ->
                            val isSelected = item.tab == selectedTab
                            val interactionSource = remember { MutableInteractionSource() }
                            val isPressed by interactionSource.collectIsPressedAsState()
                            val pressScale by animateFloatAsState(
                                targetValue = if (isPressed) 0.94f else 1f,
                                animationSpec = tween(160),
                                label = "nav_press_scale",
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (isSelected) activeColor else inactiveColor,
                                animationSpec = tween(250),
                                label = "nav_fg_color",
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
                                        modifier = Modifier.size(24.dp),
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

        // Collapsed state: left round button (current tab icon to expand) + right round Search button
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
            modifier = Modifier
                .align(Alignment.BottomStart),
        ) {
            RoundNavButton(
                icon = NetflikNavIcons.iconFor(selectedTab),
                tint = activeColor,
                surfaceColor = surfaceColor,
                borderColor = borderColor,
                contentDescription = "Show tab bar",
                onClick = onExpand,
                testTag = "nav_expand_button",
            )
        }

        val quickTarget = quickActionTabFor(selectedTab)
        val quickIcon = if (quickTarget == MainTab.SEARCH) {
            NetflikNavIcons.SearchStroke
        } else {
            NetflikNavIcons.iconFor(quickTarget)
        }
        val quickLabel = stringResource(labelResFor(quickTarget))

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
            modifier = Modifier
                .align(Alignment.BottomEnd),
        ) {
            RoundNavButton(
                icon = quickIcon,
                tint = inactiveColor,
                surfaceColor = surfaceColor,
                borderColor = borderColor,
                contentDescription = quickLabel,
                onClick = { onQuickNavigate(quickTarget) },
                testTag = "nav_quick_${quickTarget.name.lowercase()}_button",
            )
        }
    }
}

@Composable
private fun RoundNavButton(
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
        label = "round_press_scale",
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
                modifier = Modifier.size(25.dp),
            )
        }
    }
}
