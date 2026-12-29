package com.onemail.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.onemail.app.data.model.AppAccentPalette
import com.onemail.app.data.model.AppFontStyle
import com.onemail.app.data.model.DarkModePreference
import com.onemail.app.data.model.UserPreferences

@Immutable
data class OneMailTonalColors(
    val outerBg: Color,
    val sheetBg: Color,
    val sheetBorder: Color,
    val cardBg: Color,
    val cardUnreadBg: Color,
    val pillActiveBg: Color,
    val pillActiveText: Color,
    val fabBg: Color,
    val fabText: Color,
    val badgeBg: Color,
    val chipBg: Color,
    val textPrimary: Color,
    val textMuted: Color
)

val LocalOneMailColors = staticCompositionLocalOf {
    paletteTokens(AppAccentPalette.SAGE_GREEN, isDark = false)
}

fun paletteTokens(palette: AppAccentPalette, isDark: Boolean): OneMailTonalColors = when (palette) {
    AppAccentPalette.SAGE_GREEN -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF0E120F),
            sheetBg = Color(0xFF171D18),
            sheetBorder = Color(0xFF29352B),
            cardBg = Color(0xFF1C231E),
            cardUnreadBg = Color(0xFF212B23),
            pillActiveBg = Color(0xFF36523D),
            pillActiveText = Color(0xFFE2F2E6),
            fabBg = Color(0xFF7CA385),
            fabText = Color(0xFF0D1C11),
            badgeBg = Color(0xFF1C221D),
            chipBg = Color(0xFF242E26),
            textPrimary = Color(0xFFEEF3EF),
            textMuted = Color(0xFF99A89C)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFF6F4EE),
            sheetBg = Color(0xFFEBF1EC),
            sheetBorder = Color(0xFFD5E2D8),
            cardBg = Color(0xFFFAFAFA),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFAFC7B5),
            pillActiveText = Color(0xFF1A3221),
            fabBg = Color(0xFF46644E),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFEFECE2),
            chipBg = Color(0xFFDCE6DE),
            textPrimary = Color(0xFF181D19),
            textMuted = Color(0xFF5D685F)
        )
    }

    AppAccentPalette.OCEAN_BLUE -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF0C1018),
            sheetBg = Color(0xFF141B29),
            sheetBorder = Color(0xFF26324B),
            cardBg = Color(0xFF192131),
            cardUnreadBg = Color(0xFF1E283D),
            pillActiveBg = Color(0xFF27488F),
            pillActiveText = Color(0xFFE0EBFF),
            fabBg = Color(0xFF6F9BFF),
            fabText = Color(0xFF061538),
            badgeBg = Color(0xFF192233),
            chipBg = Color(0xFF202B40),
            textPrimary = Color(0xFFEDF1FA),
            textMuted = Color(0xFF99A7C4)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFF3F5FA),
            sheetBg = Color(0xFFE8EEF8),
            sheetBorder = Color(0xFFD0DDF2),
            cardBg = Color(0xFFFAFBFD),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFB3CBFA),
            pillActiveText = Color(0xFF0B2559),
            fabBg = Color(0xFF2F6BFF),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFEAEFF8),
            chipBg = Color(0xFFD8E3F6),
            textPrimary = Color(0xFF111622),
            textMuted = Color(0xFF57627A)
        )
    }

    AppAccentPalette.TERRACOTTA -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF16100E),
            sheetBg = Color(0xFF211815),
            sheetBorder = Color(0xFF3B2B25),
            cardBg = Color(0xFF271D19),
            cardUnreadBg = Color(0xFF2F231E),
            pillActiveBg = Color(0xFF6E3626),
            pillActiveText = Color(0xFFFFE4DB),
            fabBg = Color(0xFFE58A6E),
            fabText = Color(0xFF2A0F07),
            badgeBg = Color(0xFF291E1A),
            chipBg = Color(0xFF332520),
            textPrimary = Color(0xFFF8EFEA),
            textMuted = Color(0xFFBBA59D)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFFAF4F0),
            sheetBg = Color(0xFFF4EAE3),
            sheetBorder = Color(0xFFE7D5C9),
            cardBg = Color(0xFFFCFAF9),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFE7BFB0),
            pillActiveText = Color(0xFF4B1F13),
            fabBg = Color(0xFFA84B31),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFF4EBE4),
            chipBg = Color(0xFFECDDD3),
            textPrimary = Color(0xFF211815),
            textMuted = Color(0xFF756058)
        )
    }

    AppAccentPalette.LAVENDER -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF110F18),
            sheetBg = Color(0xFF1A1724),
            sheetBorder = Color(0xFF302A42),
            cardBg = Color(0xFF201C2C),
            cardUnreadBg = Color(0xFF272236),
            pillActiveBg = Color(0xFF483578),
            pillActiveText = Color(0xFFECE5FF),
            fabBg = Color(0xFFB39DF2),
            fabText = Color(0xFF1C113A),
            badgeBg = Color(0xFF211D2D),
            chipBg = Color(0xFF2A2538),
            textPrimary = Color(0xFFF2EFF9),
            textMuted = Color(0xFFA9A0C2)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFF6F4FA),
            sheetBg = Color(0xFFEEEAF7),
            sheetBorder = Color(0xFFDCD4EE),
            cardBg = Color(0xFFFCFBFE),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFCEC1EC),
            pillActiveText = Color(0xFF2A1A52),
            fabBg = Color(0xFF6449A6),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFEFEBF7),
            chipBg = Color(0xFFE3DCF2),
            textPrimary = Color(0xFF1A1722),
            textMuted = Color(0xFF655E78)
        )
    }

    AppAccentPalette.WARM_AMBER -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF15120C),
            sheetBg = Color(0xFF201B12),
            sheetBorder = Color(0xFF382F20),
            cardBg = Color(0xFF252015),
            cardUnreadBg = Color(0xFF2E271A),
            pillActiveBg = Color(0xFF614617),
            pillActiveText = Color(0xFFFFEFCE),
            fabBg = Color(0xFFE3B45A),
            fabText = Color(0xFF291B03),
            badgeBg = Color(0xFF262015),
            chipBg = Color(0xFF30281B),
            textPrimary = Color(0xFFF7F2E8),
            textMuted = Color(0xFFB8AA92)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFFAF6EE),
            sheetBg = Color(0xFFF4ECE0),
            sheetBorder = Color(0xFFE5D8C3),
            cardBg = Color(0xFFFCFBF8),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFE7CFA1),
            pillActiveText = Color(0xFF3E2B07),
            fabBg = Color(0xFF8E6214),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFF4EDE0),
            chipBg = Color(0xFFEBE0CC),
            textPrimary = Color(0xFF1F1B13),
            textMuted = Color(0xFF706552)
        )
    }

    AppAccentPalette.SLATE_MONO -> if (isDark) {
        OneMailTonalColors(
            outerBg = Color(0xFF0A0A0C),
            sheetBg = Color(0xFF151518),
            sheetBorder = Color(0xFF29292F),
            cardBg = Color(0xFF1B1B20),
            cardUnreadBg = Color(0xFF222228),
            pillActiveBg = Color(0xFF32323A),
            pillActiveText = Color(0xFFF4F4F6),
            fabBg = Color(0xFFF4F4F6),
            fabText = Color(0xFF111113),
            badgeBg = Color(0xFF1C1C20),
            chipBg = Color(0xFF25252B),
            textPrimary = Color(0xFFF4F4F6),
            textMuted = Color(0xFFA1A1AC)
        )
    } else {
        OneMailTonalColors(
            outerBg = Color(0xFFF5F5F6),
            sheetBg = Color(0xFFEAEAEF),
            sheetBorder = Color(0xFFD8D8E0),
            cardBg = Color(0xFFFAFAFC),
            cardUnreadBg = Color(0xFFFFFFFF),
            pillActiveBg = Color(0xFFC9C9D2),
            pillActiveText = Color(0xFF141416),
            fabBg = Color(0xFF18181B),
            fabText = Color(0xFFFFFFFF),
            badgeBg = Color(0xFFECECEF),
            chipBg = Color(0xFFDEDEE4),
            textPrimary = Color(0xFF111113),
            textMuted = Color(0xFF5A5A64)
        )
    }
}

private fun buildOneMailShapes(cornerRadiusDp: Int): Shapes {
    val cardR = cornerRadiusDp.coerceIn(8, 34)
    return Shapes(
        extraSmall = RoundedCornerShape((cardR * 0.4f).toInt().coerceAtLeast(6).dp),
        small = RoundedCornerShape((cardR * 0.6f).toInt().coerceAtLeast(8).dp),
        medium = RoundedCornerShape(cardR.dp),
        large = RoundedCornerShape((cardR + 4).coerceAtMost(34).dp),
        extraLarge = RoundedCornerShape((cardR + 8).coerceAtMost(38).dp)
    )
}

private fun resolveFontFamily(style: AppFontStyle): FontFamily = when (style) {
    AppFontStyle.SANS -> FontFamily.SansSerif
    AppFontStyle.ROUNDED -> FontFamily.SansSerif
    AppFontStyle.SERIF -> FontFamily.Serif
    AppFontStyle.MONO -> FontFamily.Monospace
}

private fun buildOneMailTypography(baseFontSizeSp: Float, fontStyle: AppFontStyle): Typography {
    val scale = (baseFontSizeSp / 15f).coerceIn(0.8f, 1.35f)
    val family = resolveFontFamily(fontStyle)
    val extraSpacing = if (fontStyle == AppFontStyle.ROUNDED) 0.15f else 0f
    return Typography(
        headlineMedium = TextStyle(
            fontFamily = family,
            fontSize = (25 * scale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.5 + extraSpacing).sp
        ),
        headlineSmall = TextStyle(
            fontFamily = family,
            fontSize = (21 * scale).sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3 + extraSpacing).sp
        ),
        titleLarge = TextStyle(
            fontFamily = family,
            fontSize = (18 * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = extraSpacing.sp
        ),
        titleMedium = TextStyle(
            fontFamily = family,
            fontSize = (16 * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = extraSpacing.sp
        ),
        titleSmall = TextStyle(
            fontFamily = family,
            fontSize = (14 * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = extraSpacing.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = family,
            fontSize = (15 * scale).sp,
            lineHeight = (22 * scale).sp,
            letterSpacing = extraSpacing.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = family,
            fontSize = (13.5f * scale).sp,
            lineHeight = (19 * scale).sp,
            letterSpacing = extraSpacing.sp
        ),
        bodySmall = TextStyle(
            fontFamily = family,
            fontSize = (12 * scale).sp,
            lineHeight = (17 * scale).sp,
            letterSpacing = extraSpacing.sp
        ),
        labelLarge = TextStyle(
            fontFamily = family,
            fontSize = (13 * scale).sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = extraSpacing.sp
        ),
        labelMedium = TextStyle(
            fontFamily = family,
            fontSize = (12 * scale).sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = extraSpacing.sp
        ),
        labelSmall = TextStyle(
            fontFamily = family,
            fontSize = (11 * scale).sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = extraSpacing.sp
        )
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OneMailTheme(
    preferences: UserPreferences,
    content: @Composable () -> Unit
) {
    val isDark = when (preferences.darkMode) {
        DarkModePreference.SYSTEM -> isSystemInDarkTheme()
        DarkModePreference.LIGHT -> false
        DarkModePreference.DARK -> true
    }

    val tokens = paletteTokens(preferences.accentPalette, isDark)
    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = tokens.fabBg,
            onPrimary = tokens.fabText,
            primaryContainer = tokens.pillActiveBg,
            onPrimaryContainer = tokens.pillActiveText,
            secondary = tokens.pillActiveBg,
            onSecondary = tokens.pillActiveText,
            secondaryContainer = tokens.chipBg,
            onSecondaryContainer = tokens.textPrimary,
            tertiary = Color(0xFF7AA2FF),
            background = tokens.outerBg,
            onBackground = tokens.textPrimary,
            surface = tokens.cardUnreadBg,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.sheetBg,
            onSurfaceVariant = tokens.textMuted,
            surfaceContainerLowest = tokens.outerBg,
            surfaceContainerLow = tokens.cardBg,
            surfaceContainer = tokens.sheetBg,
            surfaceContainerHigh = tokens.chipBg,
            surfaceContainerHighest = tokens.pillActiveBg,
            outline = tokens.sheetBorder,
            outlineVariant = tokens.sheetBorder
        )
    } else {
        lightColorScheme(
            primary = tokens.fabBg,
            onPrimary = tokens.fabText,
            primaryContainer = tokens.pillActiveBg,
            onPrimaryContainer = tokens.pillActiveText,
            secondary = tokens.pillActiveBg,
            onSecondary = tokens.pillActiveText,
            secondaryContainer = tokens.chipBg,
            onSecondaryContainer = tokens.textPrimary,
            tertiary = Color(0xFF2F6BFF),
            background = tokens.outerBg,
            onBackground = tokens.textPrimary,
            surface = tokens.cardUnreadBg,
            onSurface = tokens.textPrimary,
            surfaceVariant = tokens.sheetBg,
            onSurfaceVariant = tokens.textMuted,
            surfaceContainerLowest = tokens.cardUnreadBg,
            surfaceContainerLow = tokens.cardBg,
            surfaceContainer = tokens.sheetBg,
            surfaceContainerHigh = tokens.chipBg,
            surfaceContainerHighest = tokens.pillActiveBg,
            outline = tokens.sheetBorder,
            outlineVariant = tokens.sheetBorder
        )
    }

    val layoutDirection = if (preferences.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    val motionScheme = if (preferences.reduceMotion) MotionScheme.standard() else MotionScheme.expressive()

    CompositionLocalProvider(
        LocalLayoutDirection provides layoutDirection,
        LocalOneMailColors provides tokens
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            shapes = buildOneMailShapes(preferences.cornerRadiusDp),
            typography = buildOneMailTypography(preferences.fontSizeSp, preferences.fontStyle),
            motionScheme = motionScheme,
            content = content
        )
    }
}

@Composable
fun isEffectiveDarkTheme(preferences: UserPreferences): Boolean = when (preferences.darkMode) {
    DarkModePreference.SYSTEM -> isSystemInDarkTheme()
    DarkModePreference.LIGHT -> false
    DarkModePreference.DARK -> true
}
