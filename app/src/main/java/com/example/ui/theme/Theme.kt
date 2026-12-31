package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.sharedrop.domain.ThemeMode

@Immutable
data class ShareDropExtraColors(
    val surfaceElevated: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean
)

private val DarkExtraColors = ShareDropExtraColors(
    surfaceElevated = DarkSurfaceElevated,
    success = DarkSuccess,
    warning = DarkWarning,
    error = DarkError,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    isDark = true
)

private val LightExtraColors = ShareDropExtraColors(
    surfaceElevated = LightSurfaceElevated,
    success = LightSuccess,
    warning = LightWarning,
    error = LightError,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    isDark = false
)

private val LocalShareDropColors = staticCompositionLocalOf { DarkExtraColors }

private val ShareDropDarkScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkPrimary,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkTextPrimary,
    tertiary = DarkSecondary,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceElevated,
    surfaceContainerHighest = DarkSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.65f),
    error = DarkError,
    onError = DarkBackground
)

private val ShareDropLightScheme = lightColorScheme(
    primary = LightPrimary,
    onPrimary = LightOnPrimary,
    primaryContainer = LightPrimaryContainer,
    onPrimaryContainer = LightPrimary,
    secondary = LightSecondary,
    onSecondary = LightOnSecondary,
    secondaryContainer = LightSecondaryContainer,
    onSecondaryContainer = LightTextPrimary,
    tertiary = LightSecondary,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceElevated,
    surfaceContainerHighest = LightSurfaceVariant,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.8f),
    error = LightError,
    onError = Color.White
)

object ShareDropRadius {
    val chip = 10.dp
    val control = 14.dp
    val card = 18.dp
    val panel = 22.dp
}

object ShareDropSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val screen = 20.dp
    val section = 20.dp
    val major = 24.dp
    val xl = 32.dp
    val maxContentWidth = 640.dp
}

val ShareDropShapes = Shapes(
    small = RoundedCornerShape(ShareDropRadius.chip),
    medium = RoundedCornerShape(ShareDropRadius.control),
    large = RoundedCornerShape(ShareDropRadius.card),
    extraLarge = RoundedCornerShape(ShareDropRadius.panel)
)

object ShareDropThemeTokens {
    val colors: ShareDropExtraColors
        @Composable
        @ReadOnlyComposable
        get() = LocalShareDropColors.current
}

@Composable
fun ShareDropTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !useDark
                controller.isAppearanceLightNavigationBars = !useDark
            }
        }
    }
    CompositionLocalProvider(
        LocalShareDropColors provides if (useDark) DarkExtraColors else LightExtraColors
    ) {
        MaterialTheme(
            colorScheme = if (useDark) ShareDropDarkScheme else ShareDropLightScheme,
            typography = Typography,
            shapes = ShareDropShapes,
            content = content
        )
    }
}
