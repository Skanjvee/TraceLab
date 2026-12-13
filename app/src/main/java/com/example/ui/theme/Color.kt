package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// ==================== STATIC LIGHT GREY–WHITE PALETTE (Dynamic Color OFF, Light Mode) ====================
val LightGreyPrimary = Color(0xFF2B5B84)
val LightGreyOnPrimary = Color(0xFFFFFFFF)
val LightGreyPrimaryContainer = Color(0xFFD6E4F0)
val LightGreyOnPrimaryContainer = Color(0xFF0E2A42)

val LightGreySecondary = Color(0xFF4F5660)
val LightGreyOnSecondary = Color(0xFFFFFFFF)
val LightGreySecondaryContainer = Color(0xFFE0E3E7)
val LightGreyOnSecondaryContainer = Color(0xFF1E2228)

val LightGreyBackground = Color(0xFFF3F3F3)
val LightGreySurface = Color(0xFFF5F5F5)
val LightGreySurfaceContainerLowest = Color(0xFFFFFFFF)
val LightGreySurfaceContainerLow = Color(0xFFEDEDED)
val LightGreySurfaceContainer = Color(0xFFE6E6E6)
val LightGreySurfaceContainerHigh = Color(0xFFDDDDDD)
val LightGreySurfaceContainerHighest = Color(0xFFD4D4D4)
val LightGreyOnSurface = Color(0xFF1F1F1F)
val LightGreyOnSurfaceVariant = Color(0xFF555555)
val LightGreyOutline = Color(0xFF8A8A8A)
val LightGreyOutlineVariant = Color(0xFFCCCCCC)

// ==================== VS CODE DARK GREY PALETTE (Dynamic Color OFF, Dark Mode) ====================
val VsCodeDarkPrimary = Color(0xFF6CB6FF)
val VsCodeDarkOnPrimary = Color(0xFF0A243D)
val VsCodeDarkPrimaryContainer = Color(0xFF264F78)
val VsCodeDarkOnPrimaryContainer = Color(0xFFD6EBFF)

val VsCodeDarkSecondary = Color(0xFFB5BDC4)
val VsCodeDarkOnSecondary = Color(0xFF23272B)
val VsCodeDarkSecondaryContainer = Color(0xFF37373D)
val VsCodeDarkOnSecondaryContainer = Color(0xFFE2E4E8)

val VsCodeDarkBackground = Color(0xFF1E1E1E)
val VsCodeDarkSurface = Color(0xFF1E1E1E)
val VsCodeDarkSurfaceContainerLowest = Color(0xFF181818)
val VsCodeDarkSurfaceContainerLow = Color(0xFF252526)
val VsCodeDarkSurfaceContainer = Color(0xFF2D2D30)
val VsCodeDarkSurfaceContainerHigh = Color(0xFF38383C)
val VsCodeDarkSurfaceContainerHighest = Color(0xFF45454A)
val VsCodeDarkOnSurface = Color(0xFFD4D4D4)
val VsCodeDarkOnSurfaceVariant = Color(0xFF9D9D9D)
val VsCodeDarkOutline = Color(0xFF6B6B6B)
val VsCodeDarkOutlineVariant = Color(0xFF3E3E42)

// ==================== AMOLED PITCH BLACK PALETTE (Dynamic Color OFF, AMOLED Theme) ====================
val AmoledPrimary = Color(0xFF8AB4F8)
val AmoledOnPrimary = Color(0xFF001B3D)
val AmoledPrimaryContainer = Color(0xFF1A2A42)
val AmoledOnPrimaryContainer = Color(0xFFD8E6FF)

val AmoledSecondary = Color(0xFFB8B8B8)
val AmoledOnSecondary = Color(0xFF121212)
val AmoledSecondaryContainer = Color(0xFF202020)
val AmoledOnSecondaryContainer = Color(0xFFECECEC)

val AmoledBackground = Color(0xFF000000)
val AmoledSurface = Color(0xFF000000)
val AmoledSurfaceContainerLowest = Color(0xFF000000)
val AmoledSurfaceContainerLow = Color(0xFF0A0A0A)
val AmoledSurfaceContainer = Color(0xFF121212)
val AmoledSurfaceContainerHigh = Color(0xFF1B1B1B)
val AmoledSurfaceContainerHighest = Color(0xFF252525)
val AmoledOnSurface = Color(0xFFF0F0F0)
val AmoledOnSurfaceVariant = Color(0xFFA4A4A4)
val AmoledOutline = Color(0xFF5A5A5A)
val AmoledOutlineVariant = Color(0xFF282828)

// ==================== SHARED SEMANTIC TERTIARY & ERROR ====================
val PrecisionTertiaryLight = Color(0xFF9A5B13)
val PrecisionOnTertiaryLight = Color(0xFFFFFFFF)
val PrecisionTertiaryContainerLight = Color(0xFFF3EBDD)
val PrecisionOnTertiaryContainerLight = Color(0xFF3B2408)

val PrecisionTertiaryDark = Color(0xFFD49A3A)
val PrecisionOnTertiaryDark = Color(0xFF1F1404)
val PrecisionTertiaryContainerDark = Color(0xFF332818)
val PrecisionOnTertiaryContainerDark = Color(0xFFF5E6CC)

val PrecisionErrorLight = Color(0xFFBA1A1A)
val PrecisionOnErrorLight = Color(0xFFFFFFFF)
val PrecisionErrorContainerLight = Color(0xFFFFDAD6)
val PrecisionOnErrorContainerLight = Color(0xFF410002)

val PrecisionErrorDark = Color(0xFFFFB4AB)
val PrecisionOnErrorDark = Color(0xFF690005)
val PrecisionErrorContainerDark = Color(0xFF93000A)
val PrecisionOnErrorContainerDark = Color(0xFFFFDAD6)

@Immutable
data class SyntaxColors(
    val keyword: Color,
    val typeName: Color,
    val stringLit: Color,
    val numberLit: Color,
    val comment: Color,
    val functionCall: Color,
    val operator: Color,
    val activeLineBg: Color,
    val activeLineAccent: Color,
    val subExprBg: Color,
    val subExprText: Color,
    val errorLineBg: Color,
    val errorUnderline: Color,
    val breakpointDot: Color,
    val pythonBadge: Color,
    val cppBadge: Color,
    val javaBadge: Color,
    val heapAccent: Color,
    val stackAccent: Color,
    val exprAccent: Color,
    val constAccent: Color,
    val consoleBg: Color,
    val consoleStdout: Color,
    val consoleStdin: Color,
    val constActiveBg: Color,
    val constActiveBorder: Color,
    val constActiveText: Color,
    val constActiveSubtext: Color,
    val inputHighlightBg: Color,
    val inputHighlightAccent: Color,
    val inputHighlightOnAccent: Color,
    val inputHighlightText: Color
)

val DarkSyntaxColors = SyntaxColors(
    keyword = Color(0xFFC586C0),
    typeName = Color(0xFF4EC9B0),
    stringLit = Color(0xFFCE9178),
    numberLit = Color(0xFFB5CEA8),
    comment = Color(0xFF6A9955),
    functionCall = Color(0xFFDCDCAA),
    operator = Color(0xFFB4B4B4),
    activeLineBg = Color(0xFF263345),
    activeLineAccent = Color(0xFF6CB6FF),
    subExprBg = Color(0x4DD49A3A),
    subExprText = Color(0xFFF7E7CE),
    errorLineBg = Color(0x2EF87171),
    errorUnderline = Color(0xFFF87171),
    breakpointDot = Color(0xFFE51400),
    pythonBadge = Color(0xFF38BDF8),
    cppBadge = Color(0xFFA78BFA),
    javaBadge = Color(0xFFFB923C),
    heapAccent = Color(0xFF2DD4BF),
    stackAccent = Color(0xFF60A5FA),
    exprAccent = Color(0xFFD49A3A),
    constAccent = Color(0xFFF472B6),
    consoleBg = Color(0xFF181818),
    consoleStdout = Color(0xFFDCDCDC),
    consoleStdin = Color(0xFF4EC9B0),
    constActiveBg = Color(0xFF332818),
    constActiveBorder = Color(0xFFC28E3A),
    constActiveText = Color(0xFFF7E7CE),
    constActiveSubtext = Color(0xFFD9B882),
    inputHighlightBg = Color(0xFF2B2316),
    inputHighlightAccent = Color(0xFFC99136),
    inputHighlightOnAccent = Color(0xFF1C1304),
    inputHighlightText = Color(0xFFF5E6CC)
)

val LightSyntaxColors = SyntaxColors(
    keyword = Color(0xFFAF00DB),
    typeName = Color(0xFF267F99),
    stringLit = Color(0xFFA31515),
    numberLit = Color(0xFF098658),
    comment = Color(0xFF008000),
    functionCall = Color(0xFF795E26),
    operator = Color(0xFF3B3B3B),
    activeLineBg = Color(0xFFE3EEF9),
    activeLineAccent = Color(0xFF2B5B84),
    subExprBg = Color(0x52D49A3A),
    subExprText = Color(0xFF3B2408),
    errorLineBg = Color(0x22DC2626),
    errorUnderline = Color(0xFFDC2626),
    breakpointDot = Color(0xFFDC2626),
    pythonBadge = Color(0xFF0284C7),
    cppBadge = Color(0xFF7C3AED),
    javaBadge = Color(0xFFEA580C),
    heapAccent = Color(0xFF0F766E),
    stackAccent = Color(0xFF2B5B84),
    exprAccent = Color(0xFF9A5B13),
    constAccent = Color(0xFFBE185D),
    consoleBg = Color(0xFFF3F3F3),
    consoleStdout = Color(0xFF1F1F1F),
    consoleStdin = Color(0xFF0F766E),
    constActiveBg = Color(0xFFF2E8D5),
    constActiveBorder = Color(0xFFB07A2A),
    constActiveText = Color(0xFF382306),
    constActiveSubtext = Color(0xFF6B4714),
    inputHighlightBg = Color(0xFFF1E9DA),
    inputHighlightAccent = Color(0xFF9A5B13),
    inputHighlightOnAccent = Color(0xFFFFFFFF),
    inputHighlightText = Color(0xFF382306)
)

@Immutable
data class ExpressiveMotionScheme(
    val spatialDamping: Float = 0.76f,
    val spatialStiffness: Float = 360f,
    val fastSpatialDamping: Float = 0.80f,
    val fastSpatialStiffness: Float = 520f,
    val effectsStiffness: Float = 580f,
    val reducedMotion: Boolean = false
) {
    fun <T> spatialSpec(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(dampingRatio = spatialDamping, stiffness = spatialStiffness)
    }

    fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(dampingRatio = fastSpatialDamping, stiffness = fastSpatialStiffness)
    }

    fun <T> effectsSpec(): FiniteAnimationSpec<T> = if (reducedMotion) {
        snap()
    } else {
        spring(dampingRatio = 1.0f, stiffness = effectsStiffness)
    }
}

val LocalSyntaxColors = staticCompositionLocalOf { LightSyntaxColors }
val LocalExpressiveMotion = staticCompositionLocalOf { ExpressiveMotionScheme() }
