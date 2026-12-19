package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.ui.findActivity
import com.example.model.ThemeMode

private val NextaDarkColorScheme = darkColorScheme(
    primary = NextaDarkPrimary,
    onPrimary = NextaDarkOnPrimary,
    primaryContainer = Color(0xFF28436A),
    onPrimaryContainer = Color(0xFFD2E3FC),
    secondary = NextaDarkSecondary,
    onSecondary = Color(0xFF00363F),
    secondaryContainer = Color(0xFF2B2D30),
    onSecondaryContainer = NextaDarkTextPrimary,
    tertiary = IncognitoAccent,
    background = NextaDarkBackground,
    onBackground = NextaDarkTextPrimary,
    surface = NextaDarkSurface,
    onSurface = NextaDarkTextPrimary,
    surfaceVariant = NextaDarkSurfaceVariant,
    onSurfaceVariant = NextaDarkTextSecondary,
    surfaceContainerLow = NextaDarkSurfaceVariant,
    surfaceContainer = NextaDarkCard,
    surfaceContainerHigh = NextaDarkOmnibox,
    outline = NextaDarkOutline,
    outlineVariant = Color(0xFF2D2E31),
    error = NextaErrorRed,
    onError = Color(0xFF410E0B)
)

private val NextaIncognitoColorScheme = NextaDarkColorScheme.copy(
    primary = IncognitoAccent,
    onPrimary = Color(0xFF2A0C4E),
    background = IncognitoBackground,
    surface = IncognitoSurface,
    surfaceVariant = IncognitoOmnibox,
    surfaceContainer = Color(0xFF232427),
    surfaceContainerHigh = IncognitoOmnibox
)

private val NextaLightColorScheme = lightColorScheme(
    primary = NextaLightPrimary,
    onPrimary = NextaLightOnPrimary,
    primaryContainer = Color(0xFFD2E3FC),
    onPrimaryContainer = Color(0xFF041E49),
    secondary = NextaLightSecondary,
    onSecondary = Color.White,
    secondaryContainer = NextaLightSurfaceVariant,
    onSecondaryContainer = NextaLightTextPrimary,
    tertiary = Color(0xFF7B1FA2),
    background = NextaLightBackground,
    onBackground = NextaLightTextPrimary,
    surface = NextaLightSurface,
    onSurface = NextaLightTextPrimary,
    surfaceVariant = NextaLightSurfaceVariant,
    onSurfaceVariant = NextaLightTextSecondary,
    surfaceContainerLow = Color(0xFFF8F9FA),
    surfaceContainer = NextaLightCard,
    surfaceContainerHigh = NextaLightOmnibox,
    outline = NextaLightOutline,
    outlineVariant = Color(0xFFE8EAED),
    error = Color(0xFFD93025),
    onError = Color.White
)

private val NextaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun NextaBrowserTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    isIncognito: Boolean = false,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val colorScheme = when {
        isIncognito -> NextaIncognitoColorScheme
        useDark -> NextaDarkColorScheme
        else -> NextaLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val isLightBars = !(isIncognito || useDark)
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = isLightBars
                isAppearanceLightNavigationBars = isLightBars
            }
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = NextaShapes,
        content = content
    )
}
