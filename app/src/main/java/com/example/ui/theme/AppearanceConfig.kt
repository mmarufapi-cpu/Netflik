package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

enum class AppFontOption(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    DM_SANS("dm_sans", "DM Sans", "Clean editorial"),
    PLUS_JAKARTA("plus_jakarta", "Jakarta Sans", "Modern geometric"),
    OUTFIT("outfit", "Outfit", "Soft minimal"),
    SPACE_GROTESK("space_grotesk", "Space Grotesk", "Sharp modern"),
    SYSTEM("system", "System", "Device default");

    companion object {
        fun fromId(id: String?): AppFontOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: DM_SANS
    }
}

enum class HeroFontOption(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    BEBAS_NEUE("bebas_neue", "Bebas Neue", "Cinema poster"),
    OSWALD("oswald", "Oswald", "Tall theatrical"),
    PLAYFAIR("playfair", "Playfair", "Classic serif"),
    SPACE_GROTESK("space_grotesk", "Space Grotesk", "Bold modern");

    companion object {
        fun fromId(id: String?): HeroFontOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: BEBAS_NEUE
    }
}

enum class HeroTitleMode(
    val id: String,
    val label: String,
    val subtitle: String,
) {
    LOGO_OR_TEXT("logo", "Logo + Font", "Official logo when available"),
    ALWAYS_TEXT("text", "Font Only", "Always show styled title text");

    companion object {
        fun fromId(id: String?): HeroTitleMode =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: LOGO_OR_TEXT
    }
}

enum class AccentColorOption(
    val id: String,
    val label: String,
    val color: Color,
    val darkContainer: Color,
    val lightContainer: Color,
    val lightOnContainer: Color,
) {
    NETFLIK_RED(
        id = "red",
        label = "Red",
        color = Color(0xFFE50914),
        darkContainer = Color(0xFF3D0C0F),
        lightContainer = Color(0xFFFFDADA),
        lightOnContainer = Color(0xFFB80710),
    ),
    CRIMSON(
        id = "rose",
        label = "Rose",
        color = Color(0xFFE11D48),
        darkContainer = Color(0xFF3E0B1A),
        lightContainer = Color(0xFFFFD9E2),
        lightOnContainer = Color(0xFF9F1239),
    ),
    OCEAN(
        id = "ocean",
        label = "Ocean",
        color = Color(0xFF0EA5E9),
        darkContainer = Color(0xFF082D40),
        lightContainer = Color(0xFFD6F1FF),
        lightOnContainer = Color(0xFF0369A1),
    ),
    EMERALD(
        id = "emerald",
        label = "Emerald",
        color = Color(0xFF10B981),
        darkContainer = Color(0xFF072D21),
        lightContainer = Color(0xFFD1FAE5),
        lightOnContainer = Color(0xFF047857),
    ),
    AMBER(
        id = "amber",
        label = "Amber",
        color = Color(0xFFF59E0B),
        darkContainer = Color(0xFF3B2404),
        lightContainer = Color(0xFFFEF3C7),
        lightOnContainer = Color(0xFFB45309),
    );

    companion object {
        fun fromId(id: String?): AccentColorOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NETFLIK_RED
    }
}

enum class TextScaleOption(
    val id: String,
    val label: String,
    val factor: Float,
) {
    COMPACT("compact", "Compact", 0.92f),
    NORMAL("normal", "Default", 1.00f),
    LARGE("large", "Large", 1.09f);

    companion object {
        fun fromId(id: String?): TextScaleOption =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: NORMAL
    }
}

@Immutable
data class AppearanceConfig(
    val themeMode: String = "dark",
    val appFont: AppFontOption = AppFontOption.DM_SANS,
    val heroFont: HeroFontOption = HeroFontOption.BEBAS_NEUE,
    val heroTitleMode: HeroTitleMode = HeroTitleMode.LOGO_OR_TEXT,
    val accentColor: AccentColorOption = AccentColorOption.NETFLIK_RED,
    val textScale: TextScaleOption = TextScaleOption.NORMAL,
    val scrollAnimations: Boolean = true,
    val heroAutoRotate: Boolean = true,
)
