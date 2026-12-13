package com.example.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

private val NeutralDarkColorScheme = darkColorScheme(
    primary = PrecisionPrimaryDark,
    onPrimary = PrecisionOnPrimaryDark,
    primaryContainer = PrecisionPrimaryContainerDark,
    onPrimaryContainer = PrecisionOnPrimaryContainerDark,
    secondary = PrecisionSecondaryDark,
    onSecondary = PrecisionOnSecondaryDark,
    secondaryContainer = PrecisionSecondaryContainerDark,
    onSecondaryContainer = PrecisionOnSecondaryContainerDark,
    tertiary = PrecisionTertiaryDark,
    onTertiary = PrecisionOnTertiaryDark,
    tertiaryContainer = PrecisionTertiaryContainerDark,
    onTertiaryContainer = PrecisionOnTertiaryContainerDark,
    error = PrecisionErrorDark,
    onError = PrecisionOnErrorDark,
    errorContainer = PrecisionErrorContainerDark,
    onErrorContainer = PrecisionOnErrorContainerDark,
    background = NeutralDarkBackground,
    onBackground = NeutralDarkOnSurface,
    surface = NeutralDarkSurface,
    onSurface = NeutralDarkOnSurface,
    surfaceVariant = NeutralDarkSurfaceContainerHigh,
    onSurfaceVariant = NeutralDarkOnSurfaceVariant,
    surfaceContainerLowest = NeutralDarkSurfaceContainerLowest,
    surfaceContainerLow = NeutralDarkSurfaceContainerLow,
    surfaceContainer = NeutralDarkSurfaceContainer,
    surfaceContainerHigh = NeutralDarkSurfaceContainerHigh,
    surfaceContainerHighest = NeutralDarkSurfaceContainerHighest,
    outline = NeutralDarkOutline,
    outlineVariant = NeutralDarkOutlineVariant
)

private val NeutralLightColorScheme = lightColorScheme(
    primary = PrecisionPrimaryLight,
    onPrimary = PrecisionOnPrimaryLight,
    primaryContainer = PrecisionPrimaryContainerLight,
    onPrimaryContainer = PrecisionOnPrimaryContainerLight,
    secondary = PrecisionSecondaryLight,
    onSecondary = PrecisionOnSecondaryLight,
    secondaryContainer = PrecisionSecondaryContainerLight,
    onSecondaryContainer = PrecisionOnSecondaryContainerLight,
    tertiary = PrecisionTertiaryLight,
    onTertiary = PrecisionOnTertiaryLight,
    tertiaryContainer = PrecisionTertiaryContainerLight,
    onTertiaryContainer = PrecisionOnTertiaryContainerLight,
    error = PrecisionErrorLight,
    onError = PrecisionOnErrorLight,
    errorContainer = PrecisionErrorContainerLight,
    onErrorContainer = PrecisionOnErrorContainerLight,
    background = NeutralLightBackground,
    onBackground = NeutralLightOnSurface,
    surface = NeutralLightSurface,
    onSurface = NeutralLightOnSurface,
    surfaceVariant = NeutralLightSurfaceContainerHigh,
    onSurfaceVariant = NeutralLightOnSurfaceVariant,
    surfaceContainerLowest = NeutralLightSurfaceContainerLowest,
    surfaceContainerLow = NeutralLightSurfaceContainerLow,
    surfaceContainer = NeutralLightSurfaceContainer,
    surfaceContainerHigh = NeutralLightSurfaceContainerHigh,
    surfaceContainerHighest = NeutralLightSurfaceContainerHighest,
    outline = NeutralLightOutline,
    outlineVariant = NeutralLightOutlineVariant
)

// M3 Expressive Shape Scale:
// - extraSmall (6.dp) / small (8.dp): Crisp technical corners for memory cells, stack frames & array blocks
// - medium (16.dp) / large (20.dp): Expressive rounded containers for main workspace panes
// - extraLarge (28.dp): Sheets and modals
val TraceLabShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MaterialExpressiveTheme(
    themePreference: ThemePreference = ThemePreference.LIGHT,
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (useDarkTheme) {
                dynamicDarkColorScheme(context).copy(
                    tertiary = PrecisionTertiaryDark,
                    onTertiary = PrecisionOnTertiaryDark,
                    tertiaryContainer = PrecisionTertiaryContainerDark,
                    onTertiaryContainer = PrecisionOnTertiaryContainerDark
                )
            } else {
                dynamicLightColorScheme(context).copy(
                    tertiary = PrecisionTertiaryLight,
                    onTertiary = PrecisionOnTertiaryLight,
                    tertiaryContainer = PrecisionTertiaryContainerLight,
                    onTertiaryContainer = PrecisionOnTertiaryContainerLight
                )
            }
        }
        useDarkTheme -> NeutralDarkColorScheme
        else -> NeutralLightColorScheme
    }

    val syntaxColors = if (useDarkTheme) DarkSyntaxColors else LightSyntaxColors
    val motionScheme = ExpressiveMotionScheme()

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
            }
        }
    }

    CompositionLocalProvider(
        LocalSyntaxColors provides syntaxColors,
        LocalExpressiveMotion provides motionScheme
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TraceLabTypography,
            shapes = TraceLabShapes,
            content = content
        )
    }
}

@Composable
fun TraceLabTheme(
    themePreference: ThemePreference = ThemePreference.LIGHT,
    content: @Composable () -> Unit
) = MaterialExpressiveTheme(
    themePreference = themePreference,
    dynamicColor = true,
    content = content
)
