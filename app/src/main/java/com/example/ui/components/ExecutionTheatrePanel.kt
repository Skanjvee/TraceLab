package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CodeLanguage
import com.example.engine.ConsoleEntry
import com.example.engine.ExecutionSnapshot
import com.example.ui.TheaterViewMode
import com.example.ui.theatre.CallTreeView
import com.example.ui.theatre.JeliotTheaterCanvas
import com.example.ui.theatre.TerminalOutputView
import com.example.ui.theme.LocalExpressiveMotion

/**
 * Right Pane (~62% width on tablet): The Jeliot 3 "Theater" Host.
 * Compact single-row header with Theater / Call Tree / Terminal segmented switch.
 */
@Composable
fun ExecutionTheatrePanel(
    snapshot: ExecutionSnapshot?,
    language: CodeLanguage,
    viewMode: TheaterViewMode,
    consoleEntries: List<ConsoleEntry>,
    isAwaitingInput: Boolean,
    runtimeError: String?,
    isTerminalRunning: Boolean,
    hasRun: Boolean,
    traceCompleted: Boolean,
    showMemoryAddresses: Boolean,
    playbackSpeed: Float,
    onSelectViewMode: (TheaterViewMode) -> Unit,
    onPlayClick: () -> Unit,
    onStepForwardClick: () -> Unit,
    onRunTerminal: () -> Unit,
    onSubmitTerminalInput: (String) -> Unit,
    onClearTerminal: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalExpressiveMotion.current

    Surface(
        modifier = modifier.fillMaxSize(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLowest
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Compact Theater Header (38-42dp): Execution Model Label + Theater / Call Tree / Terminal Switch
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when (viewMode) {
                        TheaterViewMode.THEATER -> "Theater"
                        TheaterViewMode.CALL_TREE -> "Call Tree"
                        TheaterViewMode.TERMINAL -> "Terminal"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                TheaterModeSegmentedSwitch(
                    viewMode = viewMode,
                    onSelectViewMode = onSelectViewMode
                )
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))

            // Main Stage Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                AnimatedContent(
                    targetState = viewMode,
                    transitionSpec = {
                        fadeIn(motion.effectsSpec()) togetherWith fadeOut(motion.effectsSpec())
                    },
                    label = "theaterViewModeContent"
                ) { mode ->
                    when (mode) {
                        TheaterViewMode.THEATER -> {
                            if (snapshot == null) {
                                CleanIdleStage(
                                    language = language,
                                    onPlayClick = onPlayClick,
                                    onStepForwardClick = onStepForwardClick
                                )
                            } else {
                                JeliotTheaterCanvas(
                                    snapshot = snapshot,
                                    playbackSpeed = playbackSpeed,
                                    showMemoryAddresses = showMemoryAddresses
                                )
                            }
                        }
                        TheaterViewMode.CALL_TREE -> CallTreeView(
                            nodes = snapshot?.callTree.orEmpty()
                        )
                        TheaterViewMode.TERMINAL -> TerminalOutputView(
                            language = language,
                            entries = consoleEntries,
                            isAwaitingInput = isAwaitingInput,
                            errorMessage = runtimeError,
                            isRunning = isTerminalRunning,
                            hasRun = hasRun,
                            completed = traceCompleted,
                            onRun = onRunTerminal,
                            onSubmitInput = onSubmitTerminalInput,
                            onClear = onClearTerminal
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TheaterModeSegmentedSwitch(
    viewMode: TheaterViewMode,
    onSelectViewMode: (TheaterViewMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh
    ) {
        Row(
            modifier = Modifier.padding(2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            TheaterModePill(
                label = "Theater",
                icon = Icons.Rounded.GridView,
                selected = viewMode == TheaterViewMode.THEATER,
                onClick = { onSelectViewMode(TheaterViewMode.THEATER) },
                modifier = Modifier.testTag("theater_view_tab")
            )
            TheaterModePill(
                label = "Call Tree",
                icon = Icons.Rounded.AccountTree,
                selected = viewMode == TheaterViewMode.CALL_TREE,
                onClick = { onSelectViewMode(TheaterViewMode.CALL_TREE) },
                modifier = Modifier.testTag("call_tree_view_tab")
            )
            TheaterModePill(
                label = "Terminal",
                icon = Icons.Rounded.Terminal,
                selected = viewMode == TheaterViewMode.TERMINAL,
                onClick = { onSelectViewMode(TheaterViewMode.TERMINAL) },
                modifier = Modifier.testTag("terminal_view_tab")
            )
        }
    }
}

@Composable
private fun TheaterModePill(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalExpressiveMotion.current
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = motion.effectsSpec(),
        label = "modeSegBg_$label"
    )
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = fg
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg
            )
        }
    }
}

@Composable
private fun CleanIdleStage(
    language: CodeLanguage,
    onPlayClick: () -> Unit,
    onStepForwardClick: () -> Unit
) {
    // Show clean 4-quadrant blueprint layout preview even when idle so the Jeliot 3 architecture is immediately clear
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest),
        contentAlignment = Alignment.Center
    ) {
        // Subtle 4-quadrant crosshair background
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.weight(0.54f).fillMaxWidth()) {
                IdleQuadrantLabel("METHOD AREA", Modifier.weight(0.52f).fillMaxSize())
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                )
                IdleQuadrantLabel("EXPRESSION EVALUATION", Modifier.weight(0.48f).fillMaxSize())
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
            Row(modifier = Modifier.weight(0.46f).fillMaxWidth()) {
                IdleQuadrantLabel("CONSTANT & STATIC AREA", Modifier.weight(0.46f).fillMaxSize())
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                )
                IdleQuadrantLabel("INSTANCE & ARRAY AREA", Modifier.weight(0.54f).fillMaxSize())
            }
        }

        // Clean compact launch pill centered over the crosshair
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "${language.displayName} Ready",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onPlayClick,
                        shape = RoundedCornerShape(50),
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier.testTag("theatre_start_play_button")
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play Trace")
                    }
                    FilledTonalButton(
                        onClick = onStepForwardClick,
                        shape = RoundedCornerShape(50),
                        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
                        modifier = Modifier.testTag("theatre_start_step_button")
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Step 1")
                    }
                }
            }
        }
    }
}

@Composable
private fun IdleQuadrantLabel(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.padding(10.dp),
        contentAlignment = Alignment.TopStart
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 10.sp,
                letterSpacing = 0.8.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
        )
    }
}
