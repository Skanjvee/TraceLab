package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ConsoleEntry
import com.example.ui.theatre.RawTerminalBuffer
import com.example.ui.theatre.TerminalStdinBar
import com.example.ui.theme.LocalSyntaxColors

@Composable
fun InteractiveConsolePanel(
    entries: List<ConsoleEntry>,
    isAwaitingInput: Boolean,
    errorMessage: String?,
    isCollapsed: Boolean,
    showCollapseToggle: Boolean,
    onToggleCollapse: () -> Unit,
    onSubmitInput: (String) -> Unit,
    onResetExecution: () -> Unit,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val focusRequester = remember { FocusRequester() }
    var inputText by rememberSaveable { mutableStateOf("") }

    val submitAction = {
        onSubmitInput(inputText)
        inputText = ""
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = syntaxColors.consoleBg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clean Compact Console Header with optional collapse/expand chevron
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable(enabled = showCollapseToggle, onClick = onToggleCollapse)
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "Console & I/O",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(
                        onClick = {
                            inputText = ""
                            onResetExecution()
                        },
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

                    if (showCollapseToggle) {
                        IconButton(
                            onClick = onToggleCollapse,
                            modifier = Modifier
                                .size(28.dp)
                                .testTag("console_collapse_toggle")
                        ) {
                            Icon(
                                imageVector = if (isCollapsed) {
                                    Icons.Rounded.KeyboardArrowUp
                                } else {
                                    Icons.Rounded.KeyboardArrowDown
                                },
                                contentDescription = if (isCollapsed) "Expand console" else "Collapse console",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            if (!isCollapsed) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                )

                // Shared raw stdout/stdin stream with inline blinking cursor
                RawTerminalBuffer(
                    entries = entries,
                    errorMessage = errorMessage,
                    isAwaitingInput = isAwaitingInput,
                    pendingInput = inputText,
                    stdoutColor = syntaxColors.consoleStdout,
                    stdinColor = syntaxColors.consoleStdin,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    onTapWhenAwaitingInput = {
                        runCatching { focusRequester.requestFocus() }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("console_output_list")
                )

                if (isAwaitingInput) {
                    TerminalStdinBar(
                        inputText = inputText,
                        onInputChanged = { inputText = it },
                        onSubmit = submitAction,
                        focusRequester = focusRequester,
                        inputFieldTag = "console_input_field",
                        sendButtonTag = "console_send_button"
                    )
                }
            }
        }
    }
}
