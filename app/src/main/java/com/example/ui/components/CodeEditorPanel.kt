package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.insert
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.CodeDiagnostic
import com.example.engine.CodeLanguage
import com.example.engine.DiagnosticSeverity
import com.example.ui.theme.LocalCodeFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors
import kotlin.math.abs
import kotlin.math.roundToInt

private const val QUICK_TAB_TOKEN = "__TAB__"

private val quickSymbolsByLang = mapOf(
    CodeLanguage.PYTHON to listOf(QUICK_TAB_TOKEN, "(", ")", "[", "]", "{", "}", ":", "=", "==", "+="),
    CodeLanguage.CPP to listOf(QUICK_TAB_TOKEN, "{", "}", "(", ")", ";", "*", "&", "<<", ">>", "=="),
    CodeLanguage.JAVA to listOf(QUICK_TAB_TOKEN, "{", "}", "(", ")", ";", "[]", "=", "==", "++")
)

private data class LogicalLineMetrics(
    val lineNumber: Int,
    val topPx: Float,
    val heightPx: Float
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CodeEditorPanel(
    tabId: String,
    fileName: String,
    code: String,
    language: CodeLanguage,
    isTracing: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    canSaveToFile: Boolean,
    hasUnsavedChanges: Boolean,
    diagnostics: List<CodeDiagnostic>,
    breakpoints: Set<Int>,
    activeLine: Int?,
    activeSubExpression: String?,
    fontSizeSp: Int,
    wordWrap: Boolean,
    indentSpaces: Int,
    autoCloseBrackets: Boolean,
    showDiagnosticsExpanded: Boolean,
    onCodeChanged: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClearCode: () -> Unit,
    onSaveToFile: () -> Unit,
    onToggleBreakpoint: (Int) -> Unit,
    onToggleDiagnostics: () -> Unit,
    onAdjustFontSize: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val motion = LocalExpressiveMotion.current
    val codeFont = LocalCodeFontFamily.current
    val density = LocalDensity.current

    var isEditorFocused by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    // Modern TextFieldState keyed by tabId so BasicTextField owns its own native viewport-aware scrollState
    val textFieldState = remember(tabId) {
        TextFieldState(initialText = code, initialSelection = TextRange(code.length))
    }

    val latestExternalCode by rememberUpdatedState(code)
    val latestIsTracing by rememberUpdatedState(isTracing)
    val latestOnCodeChanged by rememberUpdatedState(onCodeChanged)
    val pendingDispatched = remember(tabId) { ArrayDeque<String>() }

    // Propagate user edits from TextFieldState -> ViewModel
    LaunchedEffect(tabId) {
        snapshotFlow { textFieldState.text.toString() }.collect { currentText ->
            if (!latestIsTracing && currentText != latestExternalCode) {
                pendingDispatched.addLast(currentText)
                if (pendingDispatched.size > 32) pendingDispatched.removeFirst()
                latestOnCodeChanged(currentText)
            }
        }
    }

    // Apply external buffer replacements (Undo, Redo, Clear, Open File, Sample Load) cleanly
    // without overwriting newer keystrokes when ViewModel echoes back a dispatched edit
    LaunchedEffect(tabId, code) {
        val echoIndex = pendingDispatched.indexOf(code)
        if (echoIndex >= 0) {
            repeat(echoIndex + 1) { pendingDispatched.removeFirst() }
            return@LaunchedEffect
        }
        val existing = textFieldState.text.toString()
        if (existing != code) {
            pendingDispatched.clear()
            val targetCursor = findEditCursorOffset(existing, code)
            textFieldState.edit {
                replace(0, length, code)
                selection = TextRange(targetCursor.coerceIn(0, length))
            }
        }
    }

    var textLayoutResult by remember(tabId) { mutableStateOf<TextLayoutResult?>(null) }

    val verticalScroll = rememberScrollState()
    val horizontalScroll = rememberScrollState()

    // Pointer & viewport tracking for edge-proximity selection handle auto-scroll fallback
    var viewportHeightPx by remember { mutableFloatStateOf(0f) }
    var isPointerPressed by remember { mutableStateOf(false) }
    var pointerLocalPos by remember { mutableStateOf(Offset.Zero) }
    var prevSelection by remember(tabId) { mutableStateOf(textFieldState.selection) }
    var draggingEndHandle by remember(tabId) { mutableStateOf(true) }

    // Track which handle (start vs end) is currently being dragged so the opposite anchor never snaps back
    LaunchedEffect(tabId) {
        snapshotFlow { textFieldState.selection }.collect { sel ->
            if (!sel.collapsed && !prevSelection.collapsed) {
                if (sel.start != prevSelection.start && sel.end == prevSelection.end) {
                    draggingEndHandle = false
                } else if (sel.end != prevSelection.end && sel.start == prevSelection.start) {
                    draggingEndHandle = true
                }
            } else if (!sel.collapsed) {
                draggingEndHandle = true
            }
            prevSelection = sel
        }
    }

    val edgeThresholdPx = with(density) { 46.dp.toPx() }
    val minScrollSpeedPxPerSec = with(density) { 180.dp.toPx() }
    val maxScrollSpeedPxPerSec = with(density) { 900.dp.toPx() }
    val horizontalPaddingPx = with(density) { 10.dp.toPx() }

    // Continuous frame-synced edge-proximity auto-scroll fallback when dragging selection handles near top/bottom edges
    LaunchedEffect(tabId, isPointerPressed, wordWrap) {
        if (!isPointerPressed) return@LaunchedEffect
        var lastFrameMs = withFrameMillis { it }
        var prevScrollValue = verticalScroll.value

        while (isPointerPressed) {
            val frameMs = withFrameMillis { it }
            val dtSec = ((frameMs - lastFrameMs).coerceIn(1L, 48L)) / 1000f
            lastFrameMs = frameMs

            val sel = textFieldState.selection
            val vh = viewportHeightPx
            if (sel.collapsed || vh <= edgeThresholdPx * 2f) {
                prevScrollValue = verticalScroll.value
                continue
            }

            val py = pointerLocalPos.y
            val direction: Float
            val proximity: Float
            when {
                py < edgeThresholdPx -> {
                    direction = -1f
                    proximity = ((edgeThresholdPx - py) / edgeThresholdPx).coerceIn(0f, 1.35f)
                }
                py > vh - edgeThresholdPx -> {
                    direction = 1f
                    proximity = ((py - (vh - edgeThresholdPx)) / edgeThresholdPx).coerceIn(0f, 1.35f)
                }
                else -> {
                    prevScrollValue = verticalScroll.value
                    continue
                }
            }

            val currentScroll = verticalScroll.value
            val nativeDelta = currentScroll - prevScrollValue
            val nativeAlreadyScrolling = (direction < 0f && nativeDelta < -1) || (direction > 0f && nativeDelta > 1)
            if (nativeAlreadyScrolling) {
                prevScrollValue = currentScroll
                continue
            }

            val canScroll = (direction < 0f && currentScroll > 0) ||
                (direction > 0f && currentScroll < verticalScroll.maxValue)
            if (!canScroll) {
                prevScrollValue = currentScroll
                continue
            }

            val normalized = proximity.coerceIn(0f, 1f)
            val speed = minScrollSpeedPxPerSec +
                (maxScrollSpeedPxPerSec - minScrollSpeedPxPerSec) * (normalized * normalized)
            val deltaPx = direction * speed * dtSec
            val consumed = verticalScroll.scrollBy(deltaPx)
            prevScrollValue = verticalScroll.value

            val layout = textLayoutResult
            if (layout != null && abs(consumed) > 0.25f) {
                val hOffset = if (!wordWrap) horizontalScroll.value.toFloat() else 0f
                val contentX = (pointerLocalPos.x + hOffset - horizontalPaddingPx).coerceAtLeast(0f)
                val contentY = (py.coerceIn(2f, vh - 2f) + verticalScroll.value.toFloat()).coerceAtLeast(0f)
                val targetOffset = layout.getOffsetForPosition(Offset(contentX, contentY))
                    .coerceIn(0, textFieldState.text.length)

                val currentSel = textFieldState.selection
                val anchor = if (draggingEndHandle) currentSel.start else currentSel.end
                val activeEnd = if (draggingEndHandle) currentSel.end else currentSel.start
                if (targetOffset != activeEnd) {
                    val newStart = minOf(anchor, targetOffset)
                    val newEnd = maxOf(anchor, targetOffset)
                    if (newStart != newEnd) {
                        textFieldState.edit {
                            selection = TextRange(newStart, newEnd)
                        }
                        if (draggingEndHandle && targetOffset < anchor) {
                            draggingEndHandle = false
                        } else if (!draggingEndHandle && targetOffset > anchor) {
                            draggingEndHandle = true
                        }
                    }
                }
            }
        }
    }

    val errorLines = remember(diagnostics) {
        diagnostics.filter { it.severity == DiagnosticSeverity.ERROR }.map { it.line }.toSet()
    }
    val warningLines = remember(diagnostics) {
        diagnostics.filter { it.severity == DiagnosticSeverity.WARNING }.map { it.line }.toSet()
    }

    val currentText = textFieldState.text.toString()
    val lines = remember(currentText) { currentText.lines().ifEmpty { listOf("") } }

    val lineHeightSp = (fontSizeSp * 1.56f)
    val fallbackLineHeightPx = with(density) { (lineHeightSp * 1.0f).dp.toPx() }

    val lineMetrics = remember(currentText, textLayoutResult, fallbackLineHeightPx) {
        val layout = textLayoutResult
        val result = ArrayList<LogicalLineMetrics>(lines.size)
        var charOffset = 0
        lines.forEachIndexed { idx, lineText ->
            val lineNum = idx + 1
            if (layout != null && layout.lineCount > 0) {
                val safeStart = charOffset.coerceIn(0, currentText.length)
                val safeEnd = (charOffset + lineText.length).coerceIn(safeStart, currentText.length)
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

    // Auto-scroll to active executing line while tracing (never interferes with manual handle dragging)
    LaunchedEffect(activeLine) {
        if (activeLine != null && !isPointerPressed && textFieldState.selection.collapsed) {
            val metric = lineMetrics.firstOrNull { it.lineNumber == activeLine }
            if (metric != null) {
                val targetScroll = (metric.topPx - 120f).coerceAtLeast(0f).roundToInt()
                verticalScroll.animateScrollTo(targetScroll)
            }
        }
    }

    val highlightedCode = remember(currentText, language, syntaxColors, errorLines, activeLine, activeSubExpression) {
        highlightCode(
            code = currentText,
            language = language,
            colors = syntaxColors,
            errorLines = errorLines,
            activeLine = activeLine,
            activeSubExpression = activeSubExpression
        )
    }

    // Auto-indent on Enter & auto-close brackets/quotes via InputTransformation (runs only on user typing)
    val editingAssistTransformation = remember(indentSpaces, autoCloseBrackets, isTracing) {
        InputTransformation {
            if (isTracing) return@InputTransformation
            if (changes.changeCount == 1) {
                val range = changes.getRange(0)
                val originalRange = changes.getOriginalRange(0)
                if (originalRange.collapsed && range.length == 1 && selection.collapsed) {
                    val insertedChar = asCharSequence()[range.start]
                    val cursor = range.end
                    if (insertedChar == '\n') {
                        val textBefore = asCharSequence().subSequence(0, range.start)
                        val prevLineStart = textBefore.lastIndexOf('\n') + 1
                        val prevLine = textBefore.subSequence(prevLineStart, textBefore.length).toString()
                        val baseIndent = prevLine.takeWhile { it == ' ' || it == '\t' }
                        val trimmedPrev = prevLine.trimEnd()
                        val extraIndent = if (trimmedPrev.endsWith('{') || trimmedPrev.endsWith(':')) {
                            " ".repeat(indentSpaces)
                        } else {
                            ""
                        }
                        val indent = baseIndent + extraIndent
                        if (indent.isNotEmpty()) {
                            insert(cursor, indent)
                            selection = TextRange(cursor + indent.length)
                        }
                    } else if (autoCloseBrackets) {
                        val closing = when (insertedChar) {
                            '(' -> ")"
                            '[' -> "]"
                            '{' -> "}"
                            '"' -> "\""
                            '\'' -> "'"
                            else -> null
                        }
                        if (closing != null) {
                            insert(cursor, closing)
                            selection = TextRange(cursor)
                        }
                    }
                }
            }
        }
    }

    val editorTextStyle = TextStyle(
        fontFamily = codeFont,
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        color = MaterialTheme.colorScheme.onSurface
    )

    val errorsCount = errorLines.size
    val warningsCount = warningLines.size

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Editor Header: Filename + Diagnostics pill + [Undo] [Redo] [Save] [Trash] [A-] [A+]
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
                        text = if (hasUnsavedChanges) "$fileName •" else fileName,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = codeFont,
                            fontWeight = FontWeight.SemiBold
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (errorsCount > 0 || warningsCount > 0) {
                        Surface(
                            onClick = onToggleDiagnostics,
                            shape = RoundedCornerShape(50),
                            color = if (errorsCount > 0) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.tertiaryContainer
                            },
                            modifier = Modifier.testTag("diagnostics_status_bar")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (errorsCount > 0) Icons.Rounded.Error else Icons.Rounded.Warning,
                                    contentDescription = "Syntax check status",
                                    tint = if (errorsCount > 0) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    },
                                    modifier = Modifier.size(12.dp)
                                )
                                Text(
                                    text = if (errorsCount > 0) "$errorsCount err" else "$warningsCount warn",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (errorsCount > 0) {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    } else {
                                        MaterialTheme.colorScheme.onTertiaryContainer
                                    }
                                )
                            }
                        }
                    }
                }

                // Right Controls: [Undo] [Redo] [Save if file-backed] [Trash] [A-] [A+]
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val undoEnabled = canUndo && !isTracing
                    val redoEnabled = canRedo && !isTracing

                    IconButton(
                        onClick = onUndo,
                        enabled = undoEnabled,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("editor_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = stringResource(R.string.action_undo),
                            modifier = Modifier.size(17.dp),
                            tint = if (undoEnabled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
                            }
                        )
                    }
                    IconButton(
                        onClick = onRedo,
                        enabled = redoEnabled,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("editor_redo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Redo,
                            contentDescription = stringResource(R.string.action_redo),
                            modifier = Modifier.size(17.dp),
                            tint = if (redoEnabled) {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f)
                            }
                        )
                    }
                    if (canSaveToFile) {
                        IconButton(
                            onClick = onSaveToFile,
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("editor_save_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = stringResource(R.string.action_save_file),
                                modifier = Modifier.size(17.dp),
                                tint = if (hasUnsavedChanges) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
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
                            text = if (showDiagnosticsExpanded && diag.hint != null) {
                                "L${diag.line}: ${diag.message} — ${diag.hint}"
                            } else {
                                "L${diag.line}: ${diag.message}"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = codeFont),
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            maxLines = if (showDiagnosticsExpanded) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Viewport-Bounded Code Editor Surface:
            // BasicTextField owns `verticalScroll` directly (restoring native viewport-aware selection auto-scroll)
            // while the line-number gutter and syntax highlight layer sync to `verticalScroll.value`.
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
            ) {
                // Crisp Line Number & Breakpoint Gutter synced to verticalScroll.value
                Box(
                    modifier = Modifier
                        .width(44.dp)
                        .fillMaxHeight()
                        .clipToBounds()
                ) {
                    val scrollOffsetPx = verticalScroll.value
                    val visibleTop = scrollOffsetPx - 120f
                    val visibleBottom = scrollOffsetPx + (if (viewportHeightPx > 0f) viewportHeightPx else 1600f) + 120f

                    lineMetrics.forEach { metric ->
                        if (metric.topPx + metric.heightPx < visibleTop || metric.topPx > visibleBottom) {
                            return@forEach
                        }
                        val lineNum = metric.lineNumber
                        val hasBp = lineNum in breakpoints
                        val isActive = activeLine == lineNum
                        val hasErr = lineNum in errorLines
                        val rowHeightDp = with(density) { metric.heightPx.toDp() }

                        Row(
                            modifier = Modifier
                                .offset { IntOffset(0, metric.topPx.roundToInt() - scrollOffsetPx) }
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
                                    fontFamily = codeFont,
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
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                )

                // Viewport-aware scrollable code area with native BasicTextField scrollState + edge auto-scroll observer
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clipToBounds()
                        .onGloballyPositioned { coords ->
                            viewportHeightPx = coords.size.height.toFloat()
                        }
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val primary = event.changes.firstOrNull()
                                    if (primary != null) {
                                        isPointerPressed = primary.pressed
                                        pointerLocalPos = primary.position
                                    } else {
                                        isPointerPressed = false
                                    }
                                }
                            }
                        }
                ) {
                    val minViewportWidth = maxWidth
                    val fieldWidthModifier = if (wordWrap) {
                        Modifier.fillMaxWidth()
                    } else {
                        Modifier.widthIn(min = minViewportWidth)
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (!wordWrap) Modifier.horizontalScroll(horizontalScroll) else Modifier)
                    ) {
                        BasicTextField(
                            state = textFieldState,
                            scrollState = verticalScroll,
                            readOnly = isTracing,
                            lineLimits = TextFieldLineLimits.MultiLine(),
                            inputTransformation = editingAssistTransformation,
                            onTextLayout = { getResult -> textLayoutResult = getResult() },
                            textStyle = editorTextStyle.copy(color = Color.Transparent),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = fieldWidthModifier
                                .fillMaxHeight()
                                .onFocusChanged { isEditorFocused = it.isFocused }
                                .testTag("code_editor_input"),
                            decorator = { innerTextField ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clipToBounds()
                                ) {
                                    // Layer 1: Active / Error line background bands synced to verticalScroll.value
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                            .graphicsLayer { translationY = -verticalScroll.value.toFloat() }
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

                                    // Layer 2: Syntax-highlighted monospace text synced 1:1 with BasicTextField's scrollState
                                    Text(
                                        text = highlightedCode,
                                        style = editorTextStyle,
                                        softWrap = wordWrap,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .wrapContentHeight(align = Alignment.Top, unbounded = true)
                                            .padding(horizontal = 10.dp)
                                            .graphicsLayer { translationY = -verticalScroll.value.toFloat() }
                                    )

                                    // Layer 3: Native viewport-aware BasicTextField (cursor, translucent selection highlight,
                                    // native selection handles, native auto-scroll, and Copy/Cut/Paste/Select All toolbar)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp)
                                    ) {
                                        innerTextField()
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Compact Symbol Helper Bar: SHOWN ONLY when editable (not tracing) with keyboard focus
            AnimatedVisibility(
                visible = !isTracing && isEditorFocused,
                enter = expandVertically(motion.fastSpatialSpec()),
                exit = shrinkVertically(motion.fastSpatialSpec())
            ) {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    val symbols = quickSymbolsByLang[language].orEmpty()
                    val indentUnit = " ".repeat(indentSpaces)
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(vertical = 5.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        items(symbols) { sym ->
                            val isTab = sym == QUICK_TAB_TOKEN
                            val label = if (isTab) "TAB" else sym
                            val insertText = if (isTab) indentUnit else sym
                            Surface(
                                onClick = {
                                    textFieldState.edit {
                                        val start = selection.min.coerceIn(0, length)
                                        val end = selection.max.coerceIn(start, length)
                                        replace(start, end, insertText)
                                        selection = TextRange(start + insertText.length)
                                    }
                                },
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.testTag("quick_sym_$label")
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = codeFont,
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

/**
 * Computes a natural cursor position after an external text replacement (e.g. Undo/Redo)
 * by locating the end of the changed region between [oldText] and [newText].
 */
private fun findEditCursorOffset(oldText: String, newText: String): Int {
    if (newText.isEmpty()) return 0
    val minLen = minOf(oldText.length, newText.length)
    var prefix = 0
    while (prefix < minLen && oldText[prefix] == newText[prefix]) {
        prefix++
    }
    var oldEnd = oldText.length - 1
    var newEnd = newText.length - 1
    while (oldEnd >= prefix && newEnd >= prefix && oldText[oldEnd] == newText[newEnd]) {
        oldEnd--
        newEnd--
    }
    return (newEnd + 1).coerceIn(0, newText.length)
}
