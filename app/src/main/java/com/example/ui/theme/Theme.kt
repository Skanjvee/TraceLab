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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

enum class ThemePreference {
    SYSTEM,
    DARK,
    LIGHT
}

/**
 * Static theme palettes used ONLY when Dynamic Color is turned off (or pre-Android 12).
 * - STANDARD: Light Grey–White in light mode, VS Code Dark Grey in dark mode.
 * - AMOLED_BLACK: Pitch Black (#000000) AMOLED dark theme.
 */
enum class StaticThemeStyle {
    STANDARD,
    AMOLED_BLACK
}

private val VsCodeDarkColorScheme = darkColorScheme(
    primary = VsCodeDarkPrimary,
    onPrimary = VsCodeDarkOnPrimary,
    primaryContainer = VsCodeDarkPrimaryContainer,
    onPrimaryContainer = VsCodeDarkOnPrimaryContainer,
    secondary = VsCodeDarkSecondary,
    onSecondary = VsCodeDarkOnSecondary,
    secondaryContainer = VsCodeDarkSecondaryContainer,
    onSecondaryContainer = VsCodeDarkOnSecondaryContainer,
    tertiary = PrecisionTertiaryDark,
    onTertiary = PrecisionOnTertiaryDark,
    tertiaryContainer = PrecisionTertiaryContainerDark,
    onTertiaryContainer = PrecisionOnTertiaryContainerDark,
    error = PrecisionErrorDark,
    onError = PrecisionOnErrorDark,
    errorContainer = PrecisionErrorContainerDark,
    onErrorContainer = PrecisionOnErrorContainerDark,
    background = VsCodeDarkBackground,
    onBackground = VsCodeDarkOnSurface,
    surface = VsCodeDarkSurface,
    onSurface = VsCodeDarkOnSurface,
    surfaceVariant = VsCodeDarkSurfaceContainerHigh,
    onSurfaceVariant = VsCodeDarkOnSurfaceVariant,
    surfaceContainerLowest = VsCodeDarkSurfaceContainerLowest,
    surfaceContainerLow = VsCodeDarkSurfaceContainerLow,
    surfaceContainer = VsCodeDarkSurfaceContainer,
    surfaceContainerHigh = VsCodeDarkSurfaceContainerHigh,
    surfaceContainerHighest = VsCodeDarkSurfaceContainerHighest,
    outline = VsCodeDarkOutline,
    outlineVariant = VsCodeDarkOutlineVariant
)

private val LightGreyColorScheme = lightColorScheme(
    primary = LightGreyPrimary,
    onPrimary = LightGreyOnPrimary,
    primaryContainer = LightGreyPrimaryContainer,
    onPrimaryContainer = LightGreyOnPrimaryContainer,
    secondary = LightGreySecondary,
    onSecondary = LightGreyOnSecondary,
    secondaryContainer = LightGreySecondaryContainer,
    onSecondaryContainer = LightGreyOnSecondaryContainer,
    tertiary = PrecisionTertiaryLight,
    onTertiary = PrecisionOnTertiaryLight,
    tertiaryContainer = PrecisionTertiaryContainerLight,
    onTertiaryContainer = PrecisionOnTertiaryContainerLight,
    error = PrecisionErrorLight,
    onError = PrecisionOnErrorLight,
    errorContainer = PrecisionErrorContainerLight,
    onErrorContainer = PrecisionOnErrorContainerLight,
    background = LightGreyBackground,
    onBackground = LightGreyOnSurface,
    surface = LightGreySurface,
    onSurface = LightGreyOnSurface,
    surfaceVariant = LightGreySurfaceContainerHigh,
    onSurfaceVariant = LightGreyOnSurfaceVariant,
    surfaceContainerLowest = LightGreySurfaceContainerLowest,
    surfaceContainerLow = LightGreySurfaceContainerLow,
    surfaceContainer = LightGreySurfaceContainer,
    surfaceContainerHigh = LightGreySurfaceContainerHigh,
    surfaceContainerHighest = LightGreySurfaceContainerHighest,
    outline = LightGreyOutline,
    outlineVariant = LightGreyOutlineVariant
)

private val AmoledBlackColorScheme = darkColorScheme(
    primary = AmoledPrimary,
    onPrimary = AmoledOnPrimary,
    primaryContainer = AmoledPrimaryContainer,
    onPrimaryContainer = AmoledOnPrimaryContainer,
    secondary = AmoledSecondary,
    onSecondary = AmoledOnSecondary,
    secondaryContainer = AmoledSecondaryContainer,
    onSecondaryContainer = AmoledOnSecondaryContainer,
    tertiary = PrecisionTertiaryDark,
    onTertiary = PrecisionOnTertiaryDark,
    tertiaryContainer = PrecisionTertiaryContainerDark,
    onTertiaryContainer = PrecisionOnTertiaryContainerDark,
    error = PrecisionErrorDark,
    onError = PrecisionOnErrorDark,
    errorContainer = PrecisionErrorContainerDark,
    onErrorContainer = PrecisionOnErrorContainerDark,
    background = AmoledBackground,
    onBackground = AmoledOnSurface,
    surface = AmoledSurface,
    onSurface = AmoledOnSurface,
    surfaceVariant = AmoledSurfaceContainerHigh,
    onSurfaceVariant = AmoledOnSurfaceVariant,
    surfaceContainerLowest = AmoledSurfaceContainerLowest,
    surfaceContainerLow = AmoledSurfaceContainerLow,
    surfaceContainer = AmoledSurfaceContainer,
    surfaceContainerHigh = AmoledSurfaceContainerHigh,
    surfaceContainerHighest = AmoledSurfaceContainerHighest,
    outline = AmoledOutline,
    outlineVariant = AmoledOutlineVariant
)

// M3 Expressive Shape Scale
val TraceLabShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MaterialExpressiveTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = true,
    staticThemeStyle: StaticThemeStyle = StaticThemeStyle.STANDARD,
    smoothAnimations: Boolean = true,
    editorFontFamily: EditorFontFamily = EditorFontFamily.JETBRAINS_MONO,
    content: @Composable () -> Unit
) {
    val dynamicActive = dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val amoledActive = !dynamicActive && staticThemeStyle == StaticThemeStyle.AMOLED_BLACK

    val useDarkTheme = when {
        amoledActive -> true
        themePreference == ThemePreference.SYSTEM -> isSystemInDarkTheme()
        themePreference == ThemePreference.DARK -> true
        else -> false
    }

    val context = LocalContext.current
    val colorScheme = when {
        dynamicActive -> {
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
        amoledActive -> AmoledBlackColorScheme
        useDarkTheme -> VsCodeDarkColorScheme
        else -> LightGreyColorScheme
    }

    val baseSyntaxColors = if (useDarkTheme) DarkSyntaxColors else LightSyntaxColors
    val syntaxColors = when {
        amoledActive -> baseSyntaxColors.copy(
            consoleBg = Color.Black,
            activeLineBg = Color(0xFF141D2B),
            activeLineAccent = AmoledPrimary
        )
        dynamicActive -> baseSyntaxColors.copy(
            activeLineAccent = colorScheme.primary,
            consoleBg = colorScheme.surfaceContainerLowest
        )
        else -> baseSyntaxColors
    }

    val motionScheme = ExpressiveMotionScheme(reducedMotion = !smoothAnimations)
    val codeFont = editorFontFamily.toFontFamily()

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
        LocalExpressiveMotion provides motionScheme,
        LocalCodeFontFamily provides codeFont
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
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    dynamicColor: Boolean = true,
    staticThemeStyle: StaticThemeStyle = StaticThemeStyle.STANDARD,
    smoothAnimations: Boolean = true,
    editorFontFamily: EditorFontFamily = EditorFontFamily.JETBRAINS_MONO,
    content: @Composable () -> Unit
) = MaterialExpressiveTheme(
    themePreference = themePreference,
    dynamicColor = dynamicColor,
    staticThemeStyle = staticThemeStyle,
    smoothAnimations = smoothAnimations,
    editorFontFamily = editorFontFamily,
    content = content
)
