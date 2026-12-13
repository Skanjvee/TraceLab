package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ConsoleEntry
import com.example.engine.ConsoleEntryType
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors

@Composable
fun InteractiveConsolePanel(
    entries: List<ConsoleEntry>,
    awaitingInputPrompt: String?,
    onSubmitInput: (String) -> Unit,
    onResetExecution: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalExpressiveMotion.current
    val syntaxColors = LocalSyntaxColors.current
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(entries.size, awaitingInputPrompt) {
        if (entries.isNotEmpty()) {
            listState.animateScrollToItem(entries.lastIndex)
        }
    }

    val isWaiting = awaitingInputPrompt != null
    val headerBg by animateColorAsState(
        targetValue = if (isWaiting) syntaxColors.inputHighlightBg else MaterialTheme.colorScheme.surfaceContainer,
        animationSpec = motion.effectsSpec(),
        label = "consoleHeaderBg"
    )

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Docked Console Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(headerBg)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Terminal,
                        contentDescription = null,
                        tint = if (isWaiting) syntaxColors.inputHighlightText else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Console & I/O",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isWaiting) syntaxColors.inputHighlightText else MaterialTheme.colorScheme.onSurface
                    )
                    if (isWaiting) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(syntaxColors.inputHighlightAccent)
                                .padding(horizontal = 7.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "INPUT",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                                color = syntaxColors.inputHighlightOnAccent
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onResetExecution,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("console_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteSweep,
                        contentDescription = stringResource(R.string.action_clear_console),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))

            // Monospace Output Log
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("console_output_list"),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (entries.isEmpty() && awaitingInputPrompt == null) {
                    item {
                        Text(
                            text = "Output from cout / System.out / print() appears here.",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                } else {
                    items(entries, key = { it.id }) { entry ->
                        ConsoleLogRow(entry = entry)
                    }
                }

                if (awaitingInputPrompt != null) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(6.dp))
                                .background(syntaxColors.inputHighlightBg)
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "stdin › ",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = syntaxColors.inputHighlightAccent
                            )
                            Text(
                                text = awaitingInputPrompt,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = syntaxColors.inputHighlightText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Inline Input Strip — highlights cleanly when waiting for cin / Scanner / input()
            val submitAction = {
                if (inputText.isNotBlank() || isWaiting) {
                    onSubmitInput(inputText)
                    inputText = ""
                }
            }
            val inputContainerBg by animateColorAsState(
                targetValue = if (isWaiting) {
                    syntaxColors.inputHighlightBg.copy(alpha = 0.72f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainer
                },
                animationSpec = motion.effectsSpec(),
                label = "consoleInputBg"
            )

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(inputContainerBg)
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = ">",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (isWaiting) syntaxColors.inputHighlightAccent else MaterialTheme.colorScheme.onSurfaceVariant
                )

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
                            text = awaitingInputPrompt ?: "Enter stdin input…",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    BasicTextField(
                        value = inputText,
                        onValueChange = { inputText = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.5.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitAction() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("console_input_field")
                    )
                }

                FilledIconButton(
                    onClick = submitAction,
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = if (isWaiting) syntaxColors.inputHighlightAccent else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (isWaiting) syntaxColors.inputHighlightOnAccent else MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    modifier = Modifier
                        .size(34.dp)
                        .testTag("console_send_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.action_send_input),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsoleLogRow(entry: ConsoleEntry) {
    val syntaxColors = LocalSyntaxColors.current
    val (prefix, textColor) = when (entry.type) {
        ConsoleEntryType.STDOUT -> "" to MaterialTheme.colorScheme.onSurface
        ConsoleEntryType.STDIN -> "in: " to syntaxColors.consoleStdin
        ConsoleEntryType.ERROR -> "err: " to MaterialTheme.colorScheme.error
        ConsoleEntryType.SYSTEM -> "# " to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Text(
        text = "$prefix${entry.text}",
        style = MaterialTheme.typography.bodySmall.copy(
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontWeight = if (entry.type == ConsoleEntryType.STDIN) FontWeight.SemiBold else FontWeight.Normal
        ),
        color = textColor,
        modifier = Modifier.fillMaxWidth()
    )
}
