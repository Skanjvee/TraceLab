package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.TextDecrease
import androidx.compose.material.icons.rounded.TextIncrease
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CodeDiagnostic
import com.example.engine.CodeLanguage
import com.example.engine.DiagnosticSeverity
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors
import kotlin.math.roundToInt

private val quickSymbolsByLang = mapOf(
    CodeLanguage.PYTHON to listOf("    ", "(", ")", "[", "]", "{", "}", ":", "=", "==", "+="),
    CodeLanguage.CPP to listOf("    ", "{", "}", "(", ")", ";", "*", "&", "<<", ">>", "=="),
    CodeLanguage.JAVA to listOf("    ", "{", "}", "(", ")", ";", "[]", "=", "==", "++")
)

private data class LogicalLineMetrics(
    val lineNumber: Int,
    val topPx: Float,
    val heightPx: Float
)

@Composable
fun CodeEditorPanel(
    code: String,
    language: CodeLanguage,
    isTracing: Boolean,
    diagnostics: List<CodeDiagnostic>,
    breakpoints: Set<Int>,
    activeLine: Int?,
    activeSubExpression: String?,
    fontSizeSp: Int,
    showDiagnosticsExpanded: Boolean,
    onCodeChanged: (String) -> Unit,
    onClearCode: () -> Unit,
    onToggleBreakpoint: (Int) -> Unit,
    onToggleDiagnostics: () -> Unit,
    onAdjustFontSize: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val motion = LocalExpressiveMotion.current
    val density = LocalDensity.current

    var isEditorFocused by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    // Preserve TextFieldValue selection so native finger tap, long-press, and drag-handle selection work smoothly
    var textFieldValue by remember(language) {
        mutableStateOf(TextFieldValue(text = code, selection = TextRange(code.length)))
    }
    LaunchedEffect(code) {
        if (textFieldValue.text != code) {
            val clampedEnd = textFieldValue.selection.end.coerceIn(0, code.length)
            textFieldValue = TextFieldValue(text = code, selection = TextRange(clampedEnd))
        }
    }

    var textLayoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    val errorLines = remember(diagnostics) {
        diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.line }.toSet()
    }
    val warningLines = remember(diagnostics) {
        diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }.map { it.line }.toSet()
    }

    val lines = remember(textFieldValue.text) { textFieldValue.text.lines().ifEmpty { listOf("") } }
    val verticalScroll = rememberScrollState()

    val lineHeightSp = (fontSizeSp * 1.56f)
    val fallbackLineHeightPx = with(density) { (lineHeightSp * 1.0f).dp.toPx() }

    val lineMetrics = remember(textFieldValue.text, textLayoutResult, fallbackLineHeightPx) {
        val layout = textLayoutResult
        val text = textFieldValue.text
        val result = ArrayList<LogicalLineMetrics>(lines.size)
        var charOffset = 0
        lines.forEachIndexed { idx, lineText ->
            val lineNum = idx + 1
            if (layout != null && layout.lineCount > 0) {
                val safeStart = charOffset.coerceIn(0, text.length)
                val safeEnd = (charOffset + lineText.length).coerceIn(safeStart, text.length)
                val startVisual = layout.getLineForOffset(safeStart).coerceIn(0, layout.lineCount - 1)
                val endVisual = layout.getLineForOffset(safeEnd).coerceIn(startVisual, layout.lineCount - 1)
                val top = layout.getLineTop(startVisual)
                val bottom = layout.getLineBottom(endVisual)
                result.add(LogicalLineMetrics(lineNum, top, (bottom - top).coerceAtLeast(fallbackLineHeightPx)))
            } else {
                result.add(LogicalLineMetrics(lineNum, idx * fallbackLineHeightPx, fallbackLineHeightPx))
            }
            charOffset += lineText.length + 1
        }
        result
    }

    // Auto-scroll to active executing line while tracing
    LaunchedEffect(activeLine) {
        if (activeLine != null) {
            val metric = lineMetrics.firstOrNull { it.lineNumber == activeLine }
            if (metric != null) {
                val targetScroll = (metric.topPx - 120f).coerceAtLeast(0f).roundToInt()
                verticalScroll.animateScrollTo(targetScroll)
            }
        }
    }

    val visualTransformation = remember(language, syntaxColors, errorLines, activeLine, activeSubExpression) {
        CodeSyntaxTransformation(
            language = language,
            colors = syntaxColors,
            errorLines = errorLines,
            activeLine = activeLine,
            activeSubExpression = activeSubExpression
        )
    }

    val errorsCount = errorLines.size
    val warningsCount = warningLines.size

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Editor Header: Filename + Diagnostics pill + [Trash] [A-] [A+]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = language.fileName,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Compact Diagnostics Pill
                    Surface(
                        onClick = onToggleDiagnostics,
                        enabled = diagnostics.isNotEmpty(),
                        shape = RoundedCornerShape(50),
                        color = when {
                            errorsCount > 0 -> MaterialTheme.colorScheme.errorContainer
                            warningsCount > 0 -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)
                        },
                        modifier = Modifier.testTag("diagnostics_status_bar")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    errorsCount > 0 -> Icons.Rounded.Error
                                    warningsCount > 0 -> Icons.Rounded.Warning
                                    else -> Icons.Rounded.CheckCircle
                                },
                                contentDescription = "Syntax check status",
                                tint = when {
                                    errorsCount > 0 -> MaterialTheme.colorScheme.onErrorContainer
                                    warningsCount > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = when {
                                    errorsCount > 0 -> "$errorsCount err"
                                    warningsCount > 0 -> "$warningsCount warn"
                                    else -> "OK"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = when {
                                    errorsCount > 0 -> MaterialTheme.colorScheme.onErrorContainer
                                    warningsCount > 0 -> MaterialTheme.colorScheme.onTertiaryContainer
                                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            )
                        }
                    }
                }

                // Right Controls: Clear Trash Icon (left of A-), A-, A+
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = { showClearConfirmDialog = true },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("editor_clear_code_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Clear editor code",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onAdjustFontSize(-1) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("editor_font_decrease")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextDecrease,
                            contentDescription = "Decrease font size",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onAdjustFontSize(1) },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("editor_font_increase")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextIncrease,
                            contentDescription = "Increase font size",
                            modifier = Modifier.size(17.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            // Expandable Inline Diagnostics Panel
            AnimatedVisibility(
                visible = diagnostics.isNotEmpty() && (showDiagnosticsExpanded || errorsCount > 0),
                enter = expandVertically(motion.fastSpatialSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec())
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        .clickable { onToggleDiagnostics() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val itemsToShow = if (showDiagnosticsExpanded) diagnostics.take(4) else diagnostics.take(1)
                    itemsToShow.forEach { diag ->
                        Text(
                            text = "L${diag.line}: ${diag.message}" + (diag.hint?.let { " — $it" } ?: ""),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = if (showDiagnosticsExpanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Full-Bleed Code Editor Surface
            val totalHeightDp = with(density) {
                val last = lineMetrics.lastOrNull()
                val px = if (last != null) last.topPx + last.heightPx + 36f else 220f
                px.toDp()
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(verticalScroll)
                    .padding(vertical = 6.dp)
            ) {
                // Background Active Line / Error Line Wash aligned via TextLayoutResult
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(totalHeightDp)
                ) {
                    lineMetrics.forEach { metric ->
                        val isActive = activeLine == metric.lineNumber
                        val isError = metric.lineNumber in errorLines
                        if (isActive || isError) {
                            val bgColor by animateColorAsState(
                                targetValue = if (isActive) syntaxColors.activeLineBg else syntaxColors.errorLineBg,
                                animationSpec = motion.effectsSpec(),
                                label = "lineBg_${metric.lineNumber}"
                            )
                            val heightDp = with(density) { metric.heightPx.toDp() }
                            Box(
                                modifier = Modifier
                                    .offset { IntOffset(0, metric.topPx.roundToInt()) }
                                    .fillMaxWidth()
                                    .height(heightDp)
                                    .background(bgColor)
                            ) {
                                if (isActive) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(syntaxColors.activeLineAccent)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    // Crisp Line Number & Breakpoint Gutter
                    Box(
                        modifier = Modifier
                            .width(44.dp)
                            .height(totalHeightDp)
                    ) {
                        lineMetrics.forEach { metric ->
                            val lineNum = metric.lineNumber
                            val hasBp = lineNum in breakpoints
                            val isActive = activeLine == lineNum
                            val hasErr = lineNum in errorLines
                            val rowHeightDp = with(density) { metric.heightPx.toDp() }

                            Row(
                                modifier = Modifier
                                    .offset { IntOffset(0, metric.topPx.roundToInt()) }
                                    .fillMaxWidth()
                                    .height(rowHeightDp)
                                    .clickable { onToggleBreakpoint(lineNum) }
                                    .padding(start = 4.dp, end = 6.dp)
                                    .testTag("gutter_line_$lineNum"),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 3.dp)
                                        .size(12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    when {
                                        isActive -> Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Active line $lineNum",
                                            tint = syntaxColors.activeLineAccent,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        hasBp -> Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(syntaxColors.breakpointDot)
                                        )
                                        hasErr -> Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error)
                                        )
                                    }
                                }

                                Text(
                                    text = "$lineNum",
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = (fontSizeSp - 2).coerceAtLeast(10).sp,
                                        lineHeight = lineHeightSp.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                        color = when {
                                            isActive -> syntaxColors.activeLineAccent
                                            hasErr -> MaterialTheme.colorScheme.error
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                        }
                                    )
                                )
                            }
                        }
                    }

                    // Hairline Gutter Divider
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(totalHeightDp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    )

                    // Automatically editable when NOT tracing; automatically read-only while tracing!
                    BasicTextField(
                        value = textFieldValue,
                        onValueChange = { updated: TextFieldValue ->
                            val textChanged = updated.text != textFieldValue.text
                            textFieldValue = updated
                            if (textChanged && !isTracing) {
                                onCodeChanged(updated.text)
                            }
                        },
                        readOnly = isTracing,
                        onTextLayout = { layout: TextLayoutResult -> textLayoutResult = layout },
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = fontSizeSp.sp,
                            lineHeight = lineHeightSp.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        visualTransformation = visualTransformation,
                        singleLine = false,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 10.dp)
                            .onFocusChanged { isEditorFocused = it.isFocused }
                            .testTag("code_editor_input")
                    )
                }
            }

            // Compact Symbol Helper Bar: SHOWN ONLY when editable (not tracing) with keyboard focus!
            AnimatedVisibility(
                visible = !isTracing && isEditorFocused,
                enter = expandVertically(motion.fastSpatialSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec())
            ) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val symbols = quickSymbolsByLang[language].orEmpty()
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 5.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(symbols) { sym ->
                            val label = if (sym == "    ") "TAB" else sym
                            Surface(
                                onClick = {
                                    val current = textFieldValue
                                    val start = current.selection.min.coerceIn(0, current.text.length)
                                    val end = current.selection.max.coerceIn(start, current.text.length)
                                    val newText = current.text.substring(0, start) + sym + current.text.substring(end)
                                    val newCursor = start + sym.length
                                    textFieldValue = TextFieldValue(newText, TextRange(newCursor))
                                    onCodeChanged(newText)
                                },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.testTag("quick_sym_$label")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.dialog_clear_code_title),
                    style = MaterialTheme.typography.titleMedium
                )
            },
            text = {
                Text(
                    text = stringResource(R.string.dialog_clear_code_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearCode()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_clear_code_button")
                ) {
                    Text(stringResource(R.string.action_clear))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.testTag("cancel_clear_code_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}
