package com.example.ui.theme

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// M3 Expressive Precision Engineering Palette — Crisp Neutral Tonal Contrast
// Primary: Precision Cobalt / Royal Indigo
val PrecisionPrimaryLight = Color(0xFF1D4ED8)
val PrecisionOnPrimaryLight = Color(0xFFFFFFFF)
val PrecisionPrimaryContainerLight = Color(0xFFDBEAFE)
val PrecisionOnPrimaryContainerLight = Color(0xFF102A6B)

val PrecisionPrimaryDark = Color(0xFF93C5FD)
val PrecisionOnPrimaryDark = Color(0xFF0A2457)
val PrecisionPrimaryContainerDark = Color(0xFF1E3A6D)
val PrecisionOnPrimaryContainerDark = Color(0xFFDBEAFE)

// Secondary: Crisp Teal (Heap / References)
val PrecisionSecondaryLight = Color(0xFF0F766E)
val PrecisionOnSecondaryLight = Color(0xFFFFFFFF)
val PrecisionSecondaryContainerLight = Color(0xFFCCFBF1)
val PrecisionOnSecondaryContainerLight = Color(0xFF073B37)

val PrecisionSecondaryDark = Color(0xFF5EEAD4)
val PrecisionOnSecondaryDark = Color(0xFF033731)
val PrecisionSecondaryContainerDark = Color(0xFF114B45)
val PrecisionOnSecondaryContainerDark = Color(0xFFCCFBF1)

// Tertiary: Muted Warm Ochre / Sand (High-contrast, glare-free Constants & Input Highlights)
val PrecisionTertiaryLight = Color(0xFF9A5B13)
val PrecisionOnTertiaryLight = Color(0xFFFFFFFF)
val PrecisionTertiaryContainerLight = Color(0xFFF3EBDD)
val PrecisionOnTertiaryContainerLight = Color(0xFF3B2408)

val PrecisionTertiaryDark = Color(0xFFD49A3A)
val PrecisionOnTertiaryDark = Color(0xFF1F1404)
val PrecisionTertiaryContainerDark = Color(0xFF332818)
val PrecisionOnTertiaryContainerDark = Color(0xFFF5E6CC)

// Error: Crisp Crimson
val PrecisionErrorLight = Color(0xFFDC2626)
val PrecisionOnErrorLight = Color(0xFFFFFFFF)
val PrecisionErrorContainerLight = Color(0xFFFEE2E2)
val PrecisionOnErrorContainerLight = Color(0xFF7F1D1D)

val PrecisionErrorDark = Color(0xFFFCA5A5)
val PrecisionOnErrorDark = Color(0xFF5F0A0A)
val PrecisionErrorContainerDark = Color(0xFF7F1D1D)
val PrecisionOnErrorContainerDark = Color(0xFFFEE2E2)

// Light Neutral Surface Container Scale (Clean Paper / Lab Precision — Jeliot 3 heritage)
val NeutralLightBackground = Color(0xFFF4F5F7)
val NeutralLightSurface = Color(0xFFF8F9FA)
val NeutralLightSurfaceContainerLowest = Color(0xFFFFFFFF)
val NeutralLightSurfaceContainerLow = Color(0xFFF3F4F6)
val NeutralLightSurfaceContainer = Color(0xFFECEEF2)
val NeutralLightSurfaceContainerHigh = Color(0xFFE4E7EC)
val NeutralLightSurfaceContainerHighest = Color(0xFFDADEE6)
val NeutralLightOnSurface = Color(0xFF111318)
val NeutralLightOnSurfaceVariant = Color(0xFF4B5563)
val NeutralLightOutline = Color(0xFF9CA3AF)
val NeutralLightOutlineVariant = Color(0xFFD1D5DB)

// Dark Neutral Surface Container Scale (High-Contrast Graphite — NOT muddy navy-purple)
val NeutralDarkBackground = Color(0xFF111214)
val NeutralDarkSurface = Color(0xFF15171A)
val NeutralDarkSurfaceContainerLowest = Color(0xFF0E1012)
val NeutralDarkSurfaceContainerLow = Color(0xFF181A1E)
val NeutralDarkSurfaceContainer = Color(0xFF1E2126)
val NeutralDarkSurfaceContainerHigh = Color(0xFF262A30)
val NeutralDarkSurfaceContainerHighest = Color(0xFF30353D)
val NeutralDarkOnSurface = Color(0xFFF3F4F6)
val NeutralDarkOnSurfaceVariant = Color(0xFF9CA3AF)
val NeutralDarkOutline = Color(0xFF6B7280)
val NeutralDarkOutlineVariant = Color(0xFF343942)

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
    keyword = Color(0xFFC084FC),
    typeName = Color(0xFF38BDF8),
    stringLit = Color(0xFF4ADE80),
    numberLit = Color(0xFFE5B567),
    comment = Color(0xFF6B7280),
    functionCall = Color(0xFF60A5FA),
    operator = Color(0xFF94A3B8),
    activeLineBg = Color(0xFF1D293D),
    activeLineAccent = Color(0xFF60A5FA),
    subExprBg = Color(0x4DD49A3A),
    subExprText = Color(0xFFF7E7CE),
    errorLineBg = Color(0x2EF87171),
    errorUnderline = Color(0xFFF87171),
    breakpointDot = Color(0xFFEF4444),
    pythonBadge = Color(0xFF38BDF8),
    cppBadge = Color(0xFFA78BFA),
    javaBadge = Color(0xFFFB923C),
    heapAccent = Color(0xFF2DD4BF),
    stackAccent = Color(0xFF60A5FA),
    exprAccent = Color(0xFFD49A3A),
    constAccent = Color(0xFFF472B6),
    consoleBg = Color(0xFF141619),
    consoleStdout = Color(0xFFE5E7EB),
    consoleStdin = Color(0xFF2DD4BF),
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
    keyword = Color(0xFF7C3AED),
    typeName = Color(0xFF0369A1),
    stringLit = Color(0xFF15803D),
    numberLit = Color(0xFF9A5B13),
    comment = Color(0xFF6B7280),
    functionCall = Color(0xFF1D4ED8),
    operator = Color(0xFF334155),
    activeLineBg = Color(0xFFE8F0FE),
    activeLineAccent = Color(0xFF1D4ED8),
    subExprBg = Color(0x52D49A3A),
    subExprText = Color(0xFF3B2408),
    errorLineBg = Color(0x22DC2626),
    errorUnderline = Color(0xFFDC2626),
    breakpointDot = Color(0xFFDC2626),
    pythonBadge = Color(0xFF0284C7),
    cppBadge = Color(0xFF7C3AED),
    javaBadge = Color(0xFFEA580C),
    heapAccent = Color(0xFF0F766E),
    stackAccent = Color(0xFF1D4ED8),
    exprAccent = Color(0xFF9A5B13),
    constAccent = Color(0xFFBE185D),
    consoleBg = Color(0xFFF3F4F6),
    consoleStdout = Color(0xFF111827),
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
    val effectsStiffness: Float = 580f
) {
    fun <T> spatialSpec(): FiniteAnimationSpec<T> = spring(
        dampingRatio = spatialDamping,
        stiffness = spatialStiffness
    )

    fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(
        dampingRatio = fastSpatialDamping,
        stiffness = fastSpatialStiffness
    )

    fun <T> effectsSpec(): FiniteAnimationSpec<T> = spring(
        dampingRatio = 1.0f,
        stiffness = effectsStiffness
    )
}

val LocalSyntaxColors = staticCompositionLocalOf { LightSyntaxColors }
val LocalExpressiveMotion = staticCompositionLocalOf { ExpressiveMotionScheme() }
