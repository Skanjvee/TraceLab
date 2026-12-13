package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.engine.CodeLanguage
import com.example.engine.ExecutionStatus
import com.example.ui.components.CodeEditorPanel
import com.example.ui.components.ExecutionTheatrePanel
import com.example.ui.components.InteractiveConsolePanel
import com.example.ui.components.PlaybackDock
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors
import com.example.ui.theme.ThemePreference

@Composable
fun TraceLabApp(
    viewModel: DebuggerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isSplitWorkspace = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Compact Top App Bar (50.dp) — Brand, Language Switcher, Theme Toggle (Templates removed)
                CompactJeliotTopBar(
                    language = uiState.language,
                    themePreference = uiState.themePreference,
                    showFullLabels = isSplitWorkspace,
                    onSelectLanguage = viewModel::selectLanguage,
                    onCycleTheme = viewModel::cycleTheme
                )

                // 2. Main Workspace (>= 85% viewport height)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (isSplitWorkspace) {
                        TabletResizableTwoPaneWorkspace(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                    } else {
                        PhoneCompactWorkspace(
                            uiState = uiState,
                            viewModel = viewModel
                        )
                    }
                }

                // 3. Sleek Single-Row Docked Bottom VCR Control Bar (60.dp on tablet)
                PlaybackDock(
                    status = uiState.executionStatus,
                    currentStepIndex = uiState.currentStepIndex,
                    totalSteps = uiState.snapshots.size,
                    activeLine = uiState.currentSnapshot?.line,
                    microStepExplanation = uiState.currentSnapshot?.narration,
                    playbackSpeed = uiState.playbackSpeed,
                    isCompactWidth = !isSplitWorkspace,
                    onSkipToStart = viewModel::skipToStart,
                    onStepBack = viewModel::stepBackward,
                    onPlayPause = {
                        viewModel.togglePlayPause()
                        if (!isSplitWorkspace && uiState.activePhoneTab == PhoneWorkspaceTab.CODE && uiState.snapshots.isEmpty()) {
                            viewModel.selectPhoneTab(PhoneWorkspaceTab.THEATRE)
                        }
                    },
                    onStepForward = viewModel::stepForward,
                    onSkipToEnd = viewModel::skipToEnd,
                    onSpeedChange = viewModel::setPlaybackSpeed
                )
            }
        }
    }
}

/**
 * Compact 50.dp M3E Top App Bar: Brand + Segmented Language Switcher (C++ | Java | Python) + Theme Toggle.
 */
@Composable
private fun CompactJeliotTopBar(
    language: CodeLanguage,
    themePreference: ThemePreference,
    showFullLabels: Boolean,
    onSelectLanguage: (CodeLanguage) -> Unit,
    onCycleTheme: () -> Unit
) {
    val syntaxColors = LocalSyntaxColors.current
    val motion = LocalExpressiveMotion.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                // Brand
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_tracelab_logo_1797177417140),
                        contentDescription = "TraceLab icon",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                    )
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                // Compact M3E Segmented Language Switcher (C++ | Java | Python)
                val orderedLanguages = remember {
                    listOf(CodeLanguage.CPP, CodeLanguage.JAVA, CodeLanguage.PYTHON)
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        orderedLanguages.forEach { lang ->
                            val selected = lang == language
                            val badgeColor = when (lang) {
                                CodeLanguage.PYTHON -> syntaxColors.pythonBadge
                                CodeLanguage.CPP -> syntaxColors.cppBadge
                                CodeLanguage.JAVA -> syntaxColors.javaBadge
                            }
                            val bg by animateColorAsState(
                                targetValue = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                animationSpec = motion.effectsSpec(),
                                label = "topLangBg"
                            )
                            Surface(
                                onClick = { onSelectLanguage(lang) },
                                shape = RoundedCornerShape(50),
                                color = bg,
                                modifier = Modifier.testTag("lang_chip_${lang.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = if (showFullLabels) 12.dp else 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(badgeColor)
                                    )
                                    Text(
                                        text = if (showFullLabels) lang.displayName else lang.shortBadge,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Theme Toggle
                IconButton(
                    onClick = onCycleTheme,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = themeIconFor(themePreference),
                        contentDescription = stringResource(R.string.action_theme),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/**
 * Exact Jeliot 3 Tablet Landscape Resizable Two-Pane Split Layout:
 * - Left Pane (~38% default width): Code Editor (~72% height) + Docked Console (~28% height)
 * - Draggable M3E Split Handle (clamped 28%..54%)
 * - Right Pane (~62% default width): Unified 4-Quadrant Theater / Call Tree
 */
@Composable
private fun TabletResizableTwoPaneWorkspace(
    uiState: DebuggerUiState,
    viewModel: DebuggerViewModel
) {
    val density = LocalDensity.current
    var leftPaneFraction by remember { mutableFloatStateOf(0.38f) }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 8.dp)
    ) {
        val totalWidthPx = with(density) { maxWidth.toPx().coerceAtLeast(1f) }
        val dragState = rememberDraggableState { deltaPx ->
            leftPaneFraction = (leftPaneFraction + deltaPx / totalWidthPx).coerceIn(0.28f, 0.54f)
        }

        Row(modifier = Modifier.fillMaxSize()) {
            // LEFT PANE (~38% width): Code Editor (72% height) + Console & I/O (28% height)
            Column(
                modifier = Modifier
                    .weight(leftPaneFraction)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CodeEditorPanel(
                    code = uiState.currentCode,
                    language = uiState.language,
                    isTracing = uiState.isTracing,
                    diagnostics = uiState.diagnostics,
                    breakpoints = uiState.currentBreakpoints,
                    activeLine = uiState.activeExecutionLine,
                    activeSubExpression = uiState.activeSubExpression,
                    fontSizeSp = uiState.editorFontSizeSp,
                    showDiagnosticsExpanded = uiState.showDiagnosticsExpanded,
                    onCodeChanged = viewModel::onCodeChanged,
                    onClearCode = viewModel::clearCode,
                    onToggleBreakpoint = viewModel::toggleBreakpoint,
                    onToggleDiagnostics = viewModel::toggleDiagnosticsExpanded,
                    onAdjustFontSize = viewModel::adjustFontSize,
                    modifier = Modifier
                        .weight(0.72f)
                        .fillMaxWidth()
                )

                InteractiveConsolePanel(
                    entries = uiState.currentSnapshot?.consoleEntries.orEmpty(),
                    awaitingInputPrompt = uiState.awaitingInputPrompt,
                    onSubmitInput = viewModel::submitConsoleInput,
                    onResetExecution = viewModel::resetExecution,
                    modifier = Modifier
                        .weight(0.28f)
                        .fillMaxWidth()
                )
            }

            // Resizable M3E Pill Drag Handle between Left & Right Panes
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .fillMaxHeight()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Horizontal
                    )
                    .testTag("pane_split_handle"),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
            }

            // RIGHT PANE (~62% width): Jeliot 3 Theater / Call Tree
            ExecutionTheatrePanel(
                snapshot = uiState.currentSnapshot,
                language = uiState.language,
                viewMode = uiState.theaterViewMode,
                playbackSpeed = uiState.playbackSpeed,
                onSelectViewMode = viewModel::selectTheaterViewMode,
                onPlayClick = viewModel::togglePlayPause,
                onStepForwardClick = viewModel::stepForward,
                modifier = Modifier
                    .weight(1f - leftPaneFraction)
                    .fillMaxHeight()
            )
        }
    }
}

@Composable
private fun PhoneCompactWorkspace(
    uiState: DebuggerUiState,
    viewModel: DebuggerViewModel
) {
    val motion = LocalExpressiveMotion.current
    BackHandler(enabled = uiState.activePhoneTab != PhoneWorkspaceTab.CODE) {
        viewModel.selectPhoneTab(PhoneWorkspaceTab.CODE)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PhoneModeSwitcher(
            activeTab = uiState.activePhoneTab,
            errorCount = uiState.errorCount,
            hasTrace = uiState.hasUnconsumedTrace,
            isAwaitingInput = uiState.executionStatus == ExecutionStatus.AWAITING_INPUT,
            onSelectTab = viewModel::selectPhoneTab
        )

        AnimatedVisibility(
            visible = uiState.awaitingInputPrompt != null && uiState.activePhoneTab != PhoneWorkspaceTab.CONSOLE
        ) {
            Surface(
                onClick = { viewModel.selectPhoneTab(PhoneWorkspaceTab.CONSOLE) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_needed_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Input needed: ${uiState.awaitingInputPrompt.orEmpty()}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "OPEN",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            AnimatedContent(
                targetState = uiState.activePhoneTab,
                transitionSpec = {
                    fadeIn(motion.effectsSpec()) togetherWith fadeOut(motion.effectsSpec())
                },
                label = "phoneTabContent"
            ) { tab ->
                when (tab) {
                    PhoneWorkspaceTab.CODE -> CodeEditorPanel(
                        code = uiState.currentCode,
                        language = uiState.language,
                        isTracing = uiState.isTracing,
                        diagnostics = uiState.diagnostics,
                        breakpoints = uiState.currentBreakpoints,
                        activeLine = uiState.activeExecutionLine,
                        activeSubExpression = uiState.activeSubExpression,
                        fontSizeSp = uiState.editorFontSizeSp,
                        showDiagnosticsExpanded = uiState.showDiagnosticsExpanded,
                        onCodeChanged = viewModel::onCodeChanged,
                        onClearCode = viewModel::clearCode,
                        onToggleBreakpoint = viewModel::toggleBreakpoint,
                        onToggleDiagnostics = viewModel::toggleDiagnosticsExpanded,
                        onAdjustFontSize = viewModel::adjustFontSize
                    )

                    PhoneWorkspaceTab.THEATRE -> ExecutionTheatrePanel(
                        snapshot = uiState.currentSnapshot,
                        language = uiState.language,
                        viewMode = uiState.theaterViewMode,
                        playbackSpeed = uiState.playbackSpeed,
                        onSelectViewMode = viewModel::selectTheaterViewMode,
                        onPlayClick = viewModel::togglePlayPause,
                        onStepForwardClick = viewModel::stepForward
                    )

                    PhoneWorkspaceTab.CONSOLE -> InteractiveConsolePanel(
                        entries = uiState.currentSnapshot?.consoleEntries.orEmpty(),
                        awaitingInputPrompt = uiState.awaitingInputPrompt,
                        onSubmitInput = viewModel::submitConsoleInput,
                        onResetExecution = viewModel::resetExecution
                    )
                }
            }
        }
    }
}

@Composable
private fun PhoneModeSwitcher(
    activeTab: PhoneWorkspaceTab,
    errorCount: Int,
    hasTrace: Boolean,
    isAwaitingInput: Boolean,
    onSelectTab: (PhoneWorkspaceTab) -> Unit
) {
    val motion = LocalExpressiveMotion.current
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            listOf(
                Triple(PhoneWorkspaceTab.CODE, stringResource(R.string.tab_code), Icons.Rounded.Code),
                Triple(PhoneWorkspaceTab.THEATRE, "Theater", Icons.Rounded.GridView),
                Triple(PhoneWorkspaceTab.CONSOLE, stringResource(R.string.tab_console), Icons.Rounded.Terminal)
            ).forEach { (tab, label, icon) ->
                val selected = activeTab == tab
                val bg by animateColorAsState(
                    targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    animationSpec = motion.effectsSpec(),
                    label = "phoneSegBg"
                )
                val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                val badge = when (tab) {
                    PhoneWorkspaceTab.CODE -> if (errorCount > 0) "$errorCount" else null
                    PhoneWorkspaceTab.THEATRE -> if (hasTrace) "●" else null
                    PhoneWorkspaceTab.CONSOLE -> if (isAwaitingInput) "!" else null
                }

                Surface(
                    onClick = { onSelectTab(tab) },
                    shape = RoundedCornerShape(50),
                    color = bg,
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                        .testTag("tab_${tab.name.lowercase()}")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = fg)
                        if (badge != null) {
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = if (tab == PhoneWorkspaceTab.CODE || tab == PhoneWorkspaceTab.CONSOLE) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun themeIconFor(preference: ThemePreference): ImageVector = when (preference) {
    ThemePreference.DARK -> Icons.Rounded.DarkMode
    ThemePreference.LIGHT -> Icons.Rounded.LightMode
    ThemePreference.SYSTEM -> Icons.Rounded.BrightnessAuto
}
