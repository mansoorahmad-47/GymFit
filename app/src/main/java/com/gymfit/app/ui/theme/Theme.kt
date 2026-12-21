package com.gymfit.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.gymfit.app.R
import com.gymfit.app.data.settings.ThemeMode

/**
 * GymFit design system tokens (design-tokens.json / design-system.md).
 * Colour roles beyond Material's live here; read them with [GymFit.colors].
 */
@Immutable
data class GymFitColors(
    val bg: Color,
    val surface: Color,
    val surfaceRaised: Color,
    val surfaceBar: Color,
    val hairline: Color,
    val borderControl: Color,
    val ink: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val accent: Color,
    val onAccent: Color,
    val accentText: Color,
    val musclePrimary: Color,
    val muscleSecondary: Color,
    val danger: Color,
    val focusRing: Color,
    val scrim: Color,
    val isDark: Boolean,
)

val DarkTokens = GymFitColors(
    bg = Color(0xFF101113),
    surface = Color(0xFF1C1D20),
    surfaceRaised = Color(0xFF28292C),
    surfaceBar = Color(0xFF101113),
    hairline = Color(0xFF303134),
    borderControl = Color(0xFF6B717A),
    ink = Color(0xFFF4F4F1),
    inkMuted = Color(0xFFA6ACB3),
    inkSubtle = Color(0xFFAEAFB3),
    accent = Color(0xFFFF6B35),
    onAccent = Color(0xFF101113),
    accentText = Color(0xFFFF7948),
    musclePrimary = Color(0xFFFF5A4A),
    muscleSecondary = Color(0xFFFFC56B),
    danger = Color(0xFFFF8A80),
    focusRing = Color(0xFFFFB08F),
    scrim = Color(0x9E000000),
    isDark = true,
)

val LightTokens = GymFitColors(
    bg = Color(0xFFFAF8F5),
    surface = Color(0xFFFFFFFF),
    surfaceRaised = Color(0xFFF0EEEB),
    surfaceBar = Color(0xFFFFFFFF),
    hairline = Color(0xFFE3E5E8),
    borderControl = Color(0xFF7E848C),
    ink = Color(0xFF101113),
    inkMuted = Color(0xFF4F555C),
    inkSubtle = Color(0xFF5F656D),
    accent = Color(0xFFFF6B35),
    onAccent = Color(0xFF101113),
    accentText = Color(0xFFB03D0C),
    musclePrimary = Color(0xFFA81E14),
    muscleSecondary = Color(0xFFB87600),
    danger = Color(0xFFB3261E),
    focusRing = Color(0xFFB03D0C),
    scrim = Color(0x7A111316),
    isDark = false,
)

val SpaceGrotesk = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.Bold),
)

val Inter = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

/** The design system's named text styles. */
object GymFitType {
    val display = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 40.sp, letterSpacing = (-0.025).em)
    val title = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.025).em)
    val titleSm = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 24.sp)
    val heading = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.025).em)
    val stat = TextStyle(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 26.sp, fontFeatureSettings = "tnum")
    val button = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 20.sp)
    val bodyStrong = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp)
    val body = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 21.sp)
    val meta = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
    val caption = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp)
    val overline = TextStyle(fontFamily = Inter, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 0.16.em)
}

val LocalGymFitColors = staticCompositionLocalOf { DarkTokens }

object GymFit {
    val colors: GymFitColors
        @Composable get() = LocalGymFitColors.current
}

private fun schemeFrom(t: GymFitColors) = if (t.isDark) {
    darkColorScheme(
        primary = t.accent, onPrimary = t.onAccent,
        primaryContainer = t.surfaceRaised, onPrimaryContainer = t.ink,
        secondary = t.accentText, onSecondary = t.onAccent,
        secondaryContainer = t.surfaceRaised, onSecondaryContainer = t.ink,
        tertiary = t.muscleSecondary, onTertiary = t.onAccent,
        tertiaryContainer = t.surfaceRaised, onTertiaryContainer = t.ink,
        background = t.bg, onBackground = t.ink,
        surface = t.bg, onSurface = t.ink,
        surfaceVariant = t.surfaceRaised, onSurfaceVariant = t.inkMuted,
        surfaceContainerLowest = t.bg, surfaceContainerLow = t.surfaceBar,
        surfaceContainer = t.surface, surfaceContainerHigh = t.surface,
        surfaceContainerHighest = t.surfaceRaised,
        outline = t.borderControl, outlineVariant = t.hairline,
        error = t.danger, onError = t.onAccent,
        errorContainer = t.surfaceRaised, onErrorContainer = t.danger,
        scrim = Color.Black,
    )
} else {
    lightColorScheme(
        primary = t.accent, onPrimary = t.onAccent,
        primaryContainer = t.surfaceRaised, onPrimaryContainer = t.ink,
        secondary = t.accentText, onSecondary = Color.White,
        secondaryContainer = t.surfaceRaised, onSecondaryContainer = t.ink,
        tertiary = t.muscleSecondary, onTertiary = Color.White,
        tertiaryContainer = t.surfaceRaised, onTertiaryContainer = t.ink,
        background = t.bg, onBackground = t.ink,
        surface = t.bg, onSurface = t.ink,
        surfaceVariant = t.surfaceRaised, onSurfaceVariant = t.inkMuted,
        surfaceContainerLowest = t.surface, surfaceContainerLow = t.surface,
        surfaceContainer = t.surface, surfaceContainerHigh = t.surface,
        surfaceContainerHighest = t.surfaceRaised,
        outline = t.borderControl, outlineVariant = t.hairline,
        error = t.danger, onError = Color.White,
        errorContainer = t.surfaceRaised, onErrorContainer = t.danger,
    )
}

private val AppTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = SpaceGrotesk),
        displayMedium = displayMedium.copy(fontFamily = SpaceGrotesk),
        displaySmall = GymFitType.display,
        headlineLarge = headlineLarge.copy(fontFamily = SpaceGrotesk, fontWeight = FontWeight.Bold),
        headlineMedium = GymFitType.heading,
        headlineSmall = GymFitType.title,
        titleLarge = GymFitType.title,
        titleMedium = GymFitType.bodyStrong.copy(fontSize = 16.sp),
        titleSmall = GymFitType.bodyStrong,
        bodyLarge = bodyLarge.copy(fontFamily = Inter),
        bodyMedium = GymFitType.body,
        bodySmall = GymFitType.meta,
        labelLarge = labelLarge.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
        labelMedium = labelMedium.copy(fontFamily = Inter, fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(fontFamily = Inter),
    )
}

@Composable
fun GymFitTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val tokens = if (dark) DarkTokens else LightTokens
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    CompositionLocalProvider(LocalGymFitColors provides tokens) {
        MaterialTheme(colorScheme = schemeFrom(tokens), typography = AppTypography, content = content)
    }
}
