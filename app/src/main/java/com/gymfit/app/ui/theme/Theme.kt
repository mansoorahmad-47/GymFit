package com.gymfit.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.gymfit.app.data.settings.ThemeMode

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF8A5C),
    onPrimary = Color(0xFF3A1000),
    primaryContainer = Color(0xFF5E2410),
    onPrimaryContainer = Color(0xFFFFDBCF),
    secondary = Color(0xFF5ED3C6),
    onSecondary = Color(0xFF00201D),
    secondaryContainer = Color(0xFF14403B),
    onSecondaryContainer = Color(0xFFB4F1E8),
    tertiary = Color(0xFFFFC857),
    onTertiary = Color(0xFF3A2A00),
    tertiaryContainer = Color(0xFF574100),
    onTertiaryContainer = Color(0xFFFFE08F),
    background = Color(0xFF0E1114),
    onBackground = Color(0xFFE5E8EC),
    surface = Color(0xFF0E1114),
    onSurface = Color(0xFFE5E8EC),
    surfaceVariant = Color(0xFF242A31),
    onSurfaceVariant = Color(0xFFA6AFBA),
    surfaceContainerLowest = Color(0xFF090B0E),
    surfaceContainerLow = Color(0xFF13171B),
    surfaceContainer = Color(0xFF171B20),
    surfaceContainerHigh = Color(0xFF1E2329),
    surfaceContainerHighest = Color(0xFF272D34),
    outline = Color(0xFF4C5560),
    outlineVariant = Color(0xFF2F363E),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF410002),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFC8460E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBCF),
    onPrimaryContainer = Color(0xFF3A1000),
    secondary = Color(0xFF006A62),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB4F1E8),
    onSecondaryContainer = Color(0xFF00201D),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE08F),
    onTertiaryContainer = Color(0xFF261A00),
    background = Color(0xFFF9F9FB),
    onBackground = Color(0xFF15191D),
    surface = Color(0xFFF9F9FB),
    onSurface = Color(0xFF15191D),
    surfaceVariant = Color(0xFFE3E7EC),
    onSurfaceVariant = Color(0xFF515A64),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFF3F4F7),
    surfaceContainer = Color(0xFFEDEFF2),
    surfaceContainerHigh = Color(0xFFE7EAEE),
    surfaceContainerHighest = Color(0xFFE0E4E9),
    outline = Color(0xFF7C858F),
    outlineVariant = Color(0xFFCBD1D8),
)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.copy(fontWeight = FontWeight.Bold),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.Bold),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
    )
}

@Composable
fun GymFitTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val context = LocalContext.current
    val colors = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> DarkColors
        else -> LightColors
    }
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
    MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
}
