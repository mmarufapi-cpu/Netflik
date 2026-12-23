package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val DmSans = FontFamily(
    Font(R.font.dm_sans, FontWeight.Normal),
    Font(R.font.dm_sans, FontWeight.Medium),
    Font(R.font.dm_sans, FontWeight.SemiBold),
    Font(R.font.dm_sans, FontWeight.Bold),
)

val PlusJakartaSans = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val Outfit = FontFamily(
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold),
    Font(R.font.outfit, FontWeight.Bold),
)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.SemiBold),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val CinemaDisplay = FontFamily(
    Font(R.font.bebas_neue, FontWeight.Normal),
    Font(R.font.bebas_neue, FontWeight.Medium),
    Font(R.font.bebas_neue, FontWeight.Bold),
)

val Oswald = FontFamily(
    Font(R.font.oswald, FontWeight.Normal),
    Font(R.font.oswald, FontWeight.Medium),
    Font(R.font.oswald, FontWeight.Bold),
)

val PlayfairDisplay = FontFamily(
    Font(R.font.playfair_display, FontWeight.Normal),
    Font(R.font.playfair_display, FontWeight.Medium),
    Font(R.font.playfair_display, FontWeight.SemiBold),
    Font(R.font.playfair_display, FontWeight.Bold),
)

fun fontFamilyForApp(option: AppFontOption): FontFamily = when (option) {
    AppFontOption.DM_SANS -> DmSans
    AppFontOption.PLUS_JAKARTA -> PlusJakartaSans
    AppFontOption.OUTFIT -> Outfit
    AppFontOption.SPACE_GROTESK -> SpaceGrotesk
    AppFontOption.SYSTEM -> FontFamily.SansSerif
}

fun fontFamilyForHero(option: HeroFontOption): FontFamily = when (option) {
    HeroFontOption.BEBAS_NEUE -> CinemaDisplay
    HeroFontOption.OSWALD -> Oswald
    HeroFontOption.PLAYFAIR -> PlayfairDisplay
    HeroFontOption.SPACE_GROTESK -> SpaceGrotesk
}

fun buildNetflikTypography(
    appFontOption: AppFontOption = AppFontOption.DM_SANS,
    heroFontOption: HeroFontOption = HeroFontOption.BEBAS_NEUE,
    scale: Float = 1.0f,
): Typography {
    val ui = fontFamilyForApp(appFontOption)
    val hero = fontFamilyForHero(heroFontOption)
    val heroDisplaySize = when (heroFontOption) {
        HeroFontOption.BEBAS_NEUE -> 54f
        HeroFontOption.OSWALD -> 46f
        HeroFontOption.PLAYFAIR -> 38f
        HeroFontOption.SPACE_GROTESK -> 40f
    }
    val heroHeadlineSize = when (heroFontOption) {
        HeroFontOption.BEBAS_NEUE -> 42f
        HeroFontOption.OSWALD -> 36f
        HeroFontOption.PLAYFAIR -> 30f
        HeroFontOption.SPACE_GROTESK -> 32f
    }
    val heroLetterSpacing = when (heroFontOption) {
        HeroFontOption.BEBAS_NEUE -> 1.2f
        HeroFontOption.OSWALD -> 0.8f
        HeroFontOption.PLAYFAIR -> 0.1f
        HeroFontOption.SPACE_GROTESK -> (-0.5f)
    }

    return Typography(
        displayLarge = TextStyle(
            fontFamily = hero,
            fontWeight = if (heroFontOption == HeroFontOption.BEBAS_NEUE) FontWeight.Normal else FontWeight.Bold,
            fontSize = (heroDisplaySize * scale).sp,
            lineHeight = (heroDisplaySize * 1.02f * scale).sp,
            letterSpacing = heroLetterSpacing.sp,
        ),
        headlineLarge = TextStyle(
            fontFamily = hero,
            fontWeight = if (heroFontOption == HeroFontOption.BEBAS_NEUE) FontWeight.Normal else FontWeight.Bold,
            fontSize = (heroHeadlineSize * scale).sp,
            lineHeight = (heroHeadlineSize * 1.05f * scale).sp,
            letterSpacing = (heroLetterSpacing * 0.75f).sp,
        ),
        displaySmall = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Bold,
            fontSize = (30f * scale).sp,
            lineHeight = (35f * scale).sp,
            letterSpacing = (-0.6).sp,
        ),
        headlineMedium = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Bold,
            fontSize = (25f * scale).sp,
            lineHeight = (30f * scale).sp,
            letterSpacing = (-0.4).sp,
        ),
        headlineSmall = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.SemiBold,
            fontSize = (21f * scale).sp,
            lineHeight = (26f * scale).sp,
            letterSpacing = (-0.3).sp,
        ),
        titleLarge = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.SemiBold,
            fontSize = (19f * scale).sp,
            lineHeight = (24f * scale).sp,
            letterSpacing = (-0.25).sp,
        ),
        titleMedium = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15.5f * scale).sp,
            lineHeight = (21f * scale).sp,
            letterSpacing = (-0.1).sp,
        ),
        titleSmall = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Medium,
            fontSize = (14f * scale).sp,
            lineHeight = (18f * scale).sp,
        ),
        bodyLarge = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Normal,
            fontSize = (15.5f * scale).sp,
            lineHeight = (23f * scale).sp,
        ),
        bodyMedium = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Normal,
            fontSize = (14f * scale).sp,
            lineHeight = (20f * scale).sp,
        ),
        bodySmall = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Normal,
            fontSize = (12.5f * scale).sp,
            lineHeight = (17f * scale).sp,
        ),
        labelLarge = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13.5f * scale).sp,
            lineHeight = (18f * scale).sp,
            letterSpacing = 0.1.sp,
        ),
        labelMedium = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Medium,
            fontSize = (12f * scale).sp,
            lineHeight = (15f * scale).sp,
        ),
        labelSmall = TextStyle(
            fontFamily = ui,
            fontWeight = FontWeight.Medium,
            fontSize = (10.5f * scale).sp,
            lineHeight = (13f * scale).sp,
            letterSpacing = 0.15.sp,
        ),
    )
}

val StreambertTypography = buildNetflikTypography()
