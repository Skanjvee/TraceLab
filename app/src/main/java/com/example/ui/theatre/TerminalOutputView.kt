package com.example.ui.theatre

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CodeLanguage
import com.example.engine.ConsoleEntry
import com.example.engine.ConsoleEntryType
import com.example.ui.theme.LocalCodeFontFamily
import com.example.ui.theme.LocalSyntaxColors

/**
 * Standard integrated Terminal panel inside the right-hand workspace switcher.
 * Displays pure raw stdout + raw echoed stdin with an inline blinking cursor when awaiting input.
 */
@Composable
fun TerminalOutputView(
    language: CodeLanguage,
    entries: List<ConsoleEntry>,
    isAwaitingInput: Boolean,
    errorMessage: String?,
    isRunning: Boolean,
    hasRun: Boolean,
    completed: Boolean,
    onRun: () -> Unit,
    onSubmitInput: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val codeFont = LocalCodeFontFamily.current
    val focusRequester = remember { FocusRequester() }
    var inputText by rememberSaveable { mutableStateOf("") }

    val submitAction = {
        onSubmitInput(inputText)
        inputText = ""
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(syntaxColors.consoleBg)
            .testTag("terminal_output_canvas")
    ) {
        // Compact Terminal Command & Action Bar (no Input status badge — blinking cursor signals stdin wait)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "$ ${runCommandFor(language)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = codeFont,
                        fontWeight = FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val statusLabel = when {
                    isRunning -> "Running"
                    errorMessage != null -> "Error"
                    else -> null
                }
                if (statusLabel != null) {
                    val (pillBg, pillFg) = if (errorMessage != null) {
                        MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(pillBg)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = codeFont,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = pillFg
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilledTonalButton(
                    onClick = onRun,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .size(width = 76.dp, height = 30.dp)
                        .testTag("terminal_run_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(3.dp))
                    Text(
                        text = "Run",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                    )
                }

                IconButton(
                    onClick = {
                        inputText = ""
                        onClear()
                    },
                    modifier = Modifier
                        .size(30.dp)
                        .testTag("terminal_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = "Clear terminal",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

        // Standard Monospace Terminal Output Stream with inline blinking cursor & live inline typing
        RawTerminalBuffer(
            entries = entries,
            errorMessage = errorMessage,
            isAwaitingInput = isAwaitingInput,
            pendingInput = inputText,
            stdoutColor = syntaxColors.consoleStdout,
            stdinColor = syntaxColors.consoleStdin,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            onTapWhenAwaitingInput = {
                runCatching { focusRequester.requestFocus() }
            },
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .testTag("terminal_output_list")
        )

        // Unobtrusive Stdin Bar when waiting for input (mirrors live typing directly at the blinking cursor)
        if (isAwaitingInput) {
            TerminalStdinBar(
                inputText = inputText,
                onInputChanged = { inputText = it },
                onSubmit = submitAction,
                focusRequester = focusRequester,
                inputFieldTag = "terminal_input_field",
                sendButtonTag = "terminal_send_button"
            )
        }
    }
}

/**
 * Shared raw terminal output stream used by BOTH Terminal and Console & I/O.
 * Renders pure stdout and raw echoed stdin (no synthetic prefixes or source-code banners)
 * and places a blinking inline cursor right at the active output position while awaiting input.
 */
@Composable
fun RawTerminalBuffer(
    entries: List<ConsoleEntry>,
    errorMessage: String?,
    isAwaitingInput: Boolean,
    pendingInput: String,
    stdoutColor: Color,
    stdinColor: Color,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    onTapWhenAwaitingInput: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scrollState = rememberScrollState()
    val errorColor = MaterialTheme.colorScheme.error
    val systemColor = MaterialTheme.colorScheme.onSurfaceVariant
    val cursorColor = MaterialTheme.colorScheme.onSurface

    val cursorAlpha = if (isAwaitingInput) {
        val infiniteTransition = rememberInfiniteTransition(label = "terminalCursorBlink")
        val alpha by infiniteTransition.animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 520, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "cursorAlpha"
        )
        if (alpha >= 0.45f) 1f else 0f
    } else {
        0f
    }

    val renderedText = remember(entries, errorMessage, isAwaitingInput, pendingInput, cursorAlpha, stdoutColor, stdinColor, errorColor, systemColor, cursorColor) {
        buildAnnotatedString {
            var endsWithNewline = true

            entries.forEach { entry ->
                when (entry.type) {
                    ConsoleEntryType.STDOUT -> {
                        withStyle(SpanStyle(color = stdoutColor)) {
                            append(entry.text)
                            if (entry.appendNewline) {
                                append("\n")
                                endsWithNewline = true
                            } else {
                                endsWithNewline = entry.text.endsWith("\n")
                            }
                        }
                    }
                    ConsoleEntryType.STDIN -> {
                        withStyle(SpanStyle(color = stdinColor)) {
                            append(entry.text)
                            if (entry.appendNewline) {
                                append("\n")
                                endsWithNewline = true
                            } else {
                                endsWithNewline = entry.text.endsWith("\n")
                            }
                        }
                    }
                    ConsoleEntryType.ERROR -> {
                        if (!endsWithNewline && length > 0) {
                            append("\n")
                        }
                        withStyle(SpanStyle(color = errorColor)) {
                            append(entry.text)
                            append("\n")
                        }
                        endsWithNewline = true
                    }
                    ConsoleEntryType.SYSTEM -> {
                        withStyle(SpanStyle(color = systemColor)) {
                            append(entry.text)
                            if (entry.appendNewline) {
                                append("\n")
                                endsWithNewline = true
                            } else {
                                endsWithNewline = entry.text.endsWith("\n")
                            }
                        }
                    }
                }
            }

            if (errorMessage != null) {
                val alreadyShown = entries.any {
                    it.type == ConsoleEntryType.ERROR && it.text.contains(errorMessage)
                }
                if (!alreadyShown) {
                    if (!endsWithNewline && length > 0) {
                        append("\n")
                    }
                    withStyle(SpanStyle(color = errorColor)) {
                        append(errorMessage)
                        append("\n")
                    }
                    endsWithNewline = true
                }
            }

            if (isAwaitingInput) {
                if (pendingInput.isNotEmpty()) {
                    withStyle(SpanStyle(color = stdinColor)) {
                        append(pendingInput)
                    }
                }
                withStyle(SpanStyle(color = cursorColor.copy(alpha = cursorAlpha))) {
                    append("█")
                }
            }
        }
    }

    LaunchedEffect(entries.size, pendingInput.length, isAwaitingInput, errorMessage) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .verticalScroll(scrollState)
            .clickable(
                enabled = isAwaitingInput,
                interactionSource = interactionSource,
                indication = null,
                onClick = onTapWhenAwaitingInput
            )
    ) {
        if (renderedText.isNotEmpty()) {
            Text(
                text = renderedText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    fontFamily = LocalCodeFontFamily.current,
                    fontSize = fontSize,
                    lineHeight = lineHeight
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/**
 * Clean, plain stdin bar shared by Terminal and Console & I/O.
 * Never displays source-code statements or variable names.
 */
@Composable
fun TerminalStdinBar(
    inputText: String,
    onInputChanged: (String) -> Unit,
    onSubmit: () -> Unit,
    focusRequester: FocusRequester,
    inputFieldTag: String,
    sendButtonTag: String
) {
    val codeFont = LocalCodeFontFamily.current
    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (inputText.isEmpty()) {
                Text(
                    text = "Type input...",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = codeFont,
                        fontSize = 12.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            BasicTextField(
                value = inputText,
                onValueChange = { next ->
                    if (next.contains('\n')) {
                        onInputChanged(next.substringBefore('\n'))
                        onSubmit()
                    } else {
                        onInputChanged(next)
                    }
                },
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = codeFont,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurface
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { onSubmit() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyUp &&
                            (event.key == Key.Enter || event.key == Key.NumPadEnter)
                        ) {
                            onSubmit()
                            true
                        } else {
                            false
                        }
                    }
                    .testTag(inputFieldTag)
            )
        }
        FilledIconButton(
            onClick = onSubmit,
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            ),
            modifier = Modifier
                .size(34.dp)
                .testTag(sendButtonTag)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Send input",
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

private fun runCommandFor(language: CodeLanguage): String = when (language) {
    CodeLanguage.CPP -> "g++ main.cpp && ./a.out"
    CodeLanguage.JAVA -> "java Main"
    CodeLanguage.PYTHON -> "python3 main.py"
}
