package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.WorkspaceTab
import com.example.engine.CodeLanguage
import com.example.engine.ExecutionStatus
import com.example.ui.components.CodeEditorPanel
import com.example.ui.components.ExecutionTheatrePanel
import com.example.ui.components.InteractiveConsolePanel
import com.example.ui.components.PlaybackDock
import com.example.ui.components.RenameTabDialog
import com.example.ui.components.WorkspaceTabStrip
import com.example.ui.settings.SettingsScreen
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors

@Composable
fun TraceLabApp(
    viewModel: DebuggerViewModel
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val motion = LocalExpressiveMotion.current
    var showNewTabDialog by remember { mutableStateOf(false) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var renamingTab by remember { mutableStateOf<WorkspaceTab?>(null) }
    var pendingSaveTabId by remember { mutableStateOf<String?>(null) }

    // Zero-permission Storage Access Framework file picker for .cpp, .java, and .py files
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openFileFromUri(uri)
        }
    }

    // Zero-permission Storage Access Framework file creator for saving tabs onto device storage
    val createDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val tabId = pendingSaveTabId
        pendingSaveTabId = null
        if (uri != null && tabId != null) {
            viewModel.saveTabToNewUri(tabId, uri)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .imePadding(),
        color = MaterialTheme.colorScheme.background
    ) {
        AnimatedContent(
            targetState = showSettings,
            transitionSpec = {
                fadeIn(motion.effectsSpec()) togetherWith fadeOut(motion.effectsSpec())
            },
            label = "workspaceOrSettings"
        ) { inSettings ->
            if (inSettings) {
                SettingsScreen(
                    prefs = uiState.preferences,
                    actions = viewModel,
                    onClose = { showSettings = false }
                )
            } else {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val isSplitWorkspace = maxWidth >= 600.dp

                    Column(modifier = Modifier.fillMaxSize()) {
                        // 1. Compact Top App Bar with File Tabs, New Tab (+) & Settings Gear
                        CompactTabbedTopBar(
                            tabs = uiState.tabs,
                            activeTabId = uiState.activeTabId,
                            isWideLayout = isSplitWorkspace,
                            onSelectTab = viewModel::selectTab,
                            onCloseTab = viewModel::closeTab,
                            onRequestNewTab = { showNewTabDialog = true },
                            onRequestRenameTab = { tab -> renamingTab = tab },
                            onRequestSaveTab = { tab ->
                                if (tab.fileUri != null && tab.hasUnsavedFileChanges) {
                                    viewModel.saveTabToExistingFile(tab.id)
                                } else {
                                    pendingSaveTabId = tab.id
                                    createDocumentLauncher.launch(tab.title)
                                }
                            },
                            onDuplicateTab = viewModel::duplicateTab,
                            onMoveTab = viewModel::moveTab,
                            onOpenSettings = { showSettings = true }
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

                            // Subtle auto-dismissing status notice for opened/saved/reset notices
                            androidx.compose.animation.AnimatedVisibility(
                                visible = uiState.statusNotice != null,
                                enter = fadeIn() + slideInVertically { -it / 2 },
                                exit = fadeOut() + slideOutVertically { -it / 2 },
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .padding(top = 10.dp)
                            ) {
                                Surface(
                                    onClick = viewModel::dismissNotice,
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.inverseSurface,
                                    tonalElevation = 4.dp,
                                    shadowElevation = 4.dp,
                                    modifier = Modifier.testTag("status_notice_pill")
                                ) {
                                    Text(
                                        text = uiState.statusNotice.orEmpty(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.inverseOnSurface,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // 3. Sleek Single-Row Docked Bottom VCR Control Bar (60.dp on tablet)
                        PlaybackDock(
                            status = uiState.executionStatus,
                            currentStepIndex = uiState.currentStepIndex,
                            totalSteps = uiState.snapshots.size,
                            activeLine = uiState.currentSnapshot?.line,
                            microStepExplanation = uiState.currentSnapshot?.narration,
                            showStepNarration = uiState.preferences.showStepNarration,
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
    }

    if (showNewTabDialog) {
        NewTabLanguageDialog(
            onDismiss = { showNewTabDialog = false },
            onChooseLanguage = { lang ->
                showNewTabDialog = false
                viewModel.createNewTab(lang)
            },
            onOpenFile = {
                showNewTabDialog = false
                openDocumentLauncher.launch(arrayOf("*/*"))
            }
        )
    }

    renamingTab?.let { targetTab ->
        RenameTabDialog(
            initialTitle = targetTab.title,
            onDismiss = { renamingTab = null },
            onConfirm = { newTitle ->
                renamingTab = null
                viewModel.renameTab(targetTab.id, newTitle)
            }
        )
    }
}

/**
 * Compact M3E Top App Bar with interactive document tabs + New Tab (+) + Settings Gear.
 * - Tablet/Wide: Single sleek 50.dp row integrating Logo, scrollable Tab Strip (+), Settings.
 * - Phone/Compact: 44.dp header row + scrollable Tab Strip (+) directly beneath.
 */
@Composable
private fun CompactTabbedTopBar(
    tabs: List<WorkspaceTab>,
    activeTabId: String,
    isWideLayout: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onRequestNewTab: () -> Unit,
    onRequestRenameTab: (WorkspaceTab) -> Unit,
    onRequestSaveTab: (WorkspaceTab) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    onOpenSettings: () -> Unit
) {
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
            if (isWideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Compact Brand
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TraceLabBrandLogo(size = 26.dp)
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    // Scrollable Top Tab Strip + New Tab (+) Button
                    WorkspaceTabStrip(
                        tabs = tabs,
                        activeTabId = activeTabId,
                        onSelectTab = onSelectTab,
                        onCloseTab = onCloseTab,
                        onRequestNewTab = onRequestNewTab,
                        onRequestRenameTab = onRequestRenameTab,
                        onRequestSaveTab = onRequestSaveTab,
                        onDuplicateTab = onDuplicateTab,
                        onMoveTab = onMoveTab,
                        modifier = Modifier.weight(1f)
                    )

                    // Settings Gear Button
                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(38.dp)
                            .testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                // Compact Phone Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TraceLabBrandLogo(size = 24.dp)
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    IconButton(
                        onClick = onOpenSettings,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.action_settings),
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }

                WorkspaceTabStrip(
                    tabs = tabs,
                    activeTabId = activeTabId,
                    onSelectTab = onSelectTab,
                    onCloseTab = onCloseTab,
                    onRequestNewTab = onRequestNewTab,
                    onRequestRenameTab = onRequestRenameTab,
                    onRequestSaveTab = onRequestSaveTab,
                    onDuplicateTab = onDuplicateTab,
                    onMoveTab = onMoveTab,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

@Composable
private fun TraceLabBrandLogo(
    size: Dp,
    modifier: Modifier = Modifier
) {
    val isDarkSurface = MaterialTheme.colorScheme.surfaceContainer.luminance() < 0.5f
    val logoRes = if (isDarkSurface) {
        R.drawable.ic_tracelab_glyph_white
    } else {
        R.drawable.ic_tracelab_glyph_black
    }
    Image(
        painter = painterResource(id = logoRes),
        contentDescription = stringResource(R.string.app_name),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .size(size)
            .testTag("tracelab_brand_logo")
    )
}

@Composable
private fun NewTabLanguageDialog(
    onDismiss: () -> Unit,
    onChooseLanguage: (CodeLanguage) -> Unit,
    onOpenFile: () -> Unit
) {
    val syntaxColors = LocalSyntaxColors.current
    val options = remember {
        listOf(
            Triple(CodeLanguage.CPP, "C++", ".cpp"),
            Triple(CodeLanguage.JAVA, "Java", ".java"),
            Triple(CodeLanguage.PYTHON, "Python", ".py")
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.dialog_new_tab_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.dialog_new_tab_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                options.forEach { (lang, label, ext) ->
                    val accent = when (lang) {
                        CodeLanguage.CPP -> syntaxColors.cppBadge
                        CodeLanguage.JAVA -> syntaxColors.javaBadge
                        CodeLanguage.PYTHON -> syntaxColors.pythonBadge
                    }
                    Surface(
                        onClick = { onChooseLanguage(lang) },
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                            .testTag("new_tab_lang_${lang.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = ext,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 2.dp),
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
                )

                // Open existing .cpp / .java / .py file directly from the New Tab popup
                Surface(
                    onClick = onOpenFile,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_tab_open_file_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = stringResource(R.string.action_open_file),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = ".cpp  .java  .py",
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_new_tab_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}

/**
 * Exact Jeliot 3 Tablet Landscape Resizable Two-Pane Split Layout:
 * - Left Pane (~38% default width): Code Editor (~72% height) + Docked Console (~28% height)
 * - Draggable M3E Split Handle (clamped 28%..54%)
 * - Right Pane (~62% default width): Unified 4-Quadrant Theater / Call Tree / Terminal
 */
@Composable
private fun TabletResizableTwoPaneWorkspace(
    uiState: DebuggerUiState,
    viewModel: DebuggerViewModel
) {
    val density = LocalDensity.current
    val motion = LocalExpressiveMotion.current
    var leftPaneFraction by remember { mutableFloatStateOf(0.38f) }
    val activeTab = uiState.activeTab
    val prefs = uiState.preferences
    val showConsole = uiState.theaterViewMode != TheaterViewMode.TERMINAL || !prefs.autoHideLeftConsole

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
            // LEFT PANE (~38% width): Code Editor + smoothly animated Console & I/O (auto-hidden when Terminal is active)
            BoxWithConstraints(
                modifier = Modifier
                    .weight(leftPaneFraction)
                    .fillMaxHeight()
            ) {
                val collapsedConsoleHeight = 36.dp
                val expandedConsoleHeight = (maxHeight * 0.28f).coerceIn(120.dp, maxHeight * 0.45f)
                val targetConsoleHeight = when {
                    !showConsole -> 0.dp
                    uiState.isConsoleCollapsed -> collapsedConsoleHeight
                    else -> expandedConsoleHeight
                }
                val targetGapHeight = if (showConsole) 8.dp else 0.dp

                val animatedConsoleHeight by animateDpAsState(
                    targetValue = targetConsoleHeight,
                    animationSpec = motion.spatialSpec(),
                    label = "leftPaneConsoleHeight"
                )
                val animatedGapHeight by animateDpAsState(
                    targetValue = targetGapHeight,
                    animationSpec = motion.spatialSpec(),
                    label = "leftPaneConsoleGap"
                )

                Column(modifier = Modifier.fillMaxSize()) {
                    CodeEditorPanel(
                        tabId = activeTab.id,
                        fileName = activeTab.title,
                        code = activeTab.code,
                        language = activeTab.language,
                        isTracing = uiState.isTracing,
                        canUndo = uiState.canUndo,
                        canRedo = uiState.canRedo,
                        canSaveToFile = activeTab.fileUri != null,
                        hasUnsavedChanges = activeTab.hasUnsavedFileChanges,
                        diagnostics = uiState.diagnostics,
                        breakpoints = uiState.currentBreakpoints,
                        activeLine = uiState.activeExecutionLine,
                        activeSubExpression = uiState.activeSubExpression,
                        fontSizeSp = uiState.editorFontSizeSp,
                        wordWrap = prefs.wordWrap,
                        indentSpaces = prefs.indentSpaces,
                        autoCloseBrackets = prefs.autoCloseBrackets,
                        showDiagnosticsExpanded = uiState.showDiagnosticsExpanded,
                        onCodeChanged = viewModel::onCodeChanged,
                        onUndo = viewModel::undoCode,
                        onRedo = viewModel::redoCode,
                        onClearCode = viewModel::clearCode,
                        onSaveToFile = viewModel::saveActiveTabToFile,
                        onToggleBreakpoint = viewModel::toggleBreakpoint,
                        onToggleDiagnostics = viewModel::toggleDiagnosticsExpanded,
                        onAdjustFontSize = viewModel::adjustFontSize,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                    )

                    if (animatedGapHeight > 0.5.dp) {
                        Spacer(modifier = Modifier.height(animatedGapHeight))
                    }

                    if (animatedConsoleHeight > 0.5.dp) {
                        InteractiveConsolePanel(
                            entries = uiState.sharedConsoleEntries,
                            isAwaitingInput = uiState.isAwaitingInput,
                            errorMessage = uiState.runtimeError,
                            isCollapsed = uiState.isConsoleCollapsed,
                            showCollapseToggle = true,
                            onToggleCollapse = viewModel::toggleConsoleCollapsed,
                            onSubmitInput = viewModel::submitConsoleInput,
                            onResetExecution = viewModel::resetExecution,
                            modifier = Modifier
                                .height(animatedConsoleHeight)
                                .fillMaxWidth()
                        )
                    }
                }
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

            // RIGHT PANE (~62% width): Jeliot 3 Theater / Call Tree / Terminal
            ExecutionTheatrePanel(
                snapshot = uiState.currentSnapshot,
                language = uiState.language,
                viewMode = uiState.theaterViewMode,
                consoleEntries = uiState.sharedConsoleEntries,
                isAwaitingInput = uiState.isAwaitingInput,
                runtimeError = uiState.runtimeError,
                isTerminalRunning = uiState.isTerminalRunning,
                hasRun = uiState.hasUnconsumedTrace,
                traceCompleted = uiState.traceCompleted,
                showMemoryAddresses = prefs.showMemoryAddresses,
                playbackSpeed = uiState.playbackSpeed,
                onSelectViewMode = viewModel::selectTheaterViewMode,
                onPlayClick = viewModel::togglePlayPause,
                onStepForwardClick = viewModel::stepForward,
                onRunTerminal = viewModel::runInTerminal,
                onSubmitTerminalInput = viewModel::submitConsoleInput,
                onClearTerminal = viewModel::clearTerminal,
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
    val activeTab = uiState.activeTab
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
            visible = uiState.isAwaitingInput &&
                uiState.activePhoneTab != PhoneWorkspaceTab.CONSOLE &&
                !(uiState.activePhoneTab == PhoneWorkspaceTab.THEATRE && uiState.theaterViewMode == TheaterViewMode.TERMINAL)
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
                        text = "Program waiting for input",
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
                        tabId = activeTab.id,
                        fileName = activeTab.title,
                        code = activeTab.code,
                        language = activeTab.language,
                        isTracing = uiState.isTracing,
                        canUndo = uiState.canUndo,
                        canRedo = uiState.canRedo,
                        canSaveToFile = activeTab.fileUri != null,
                        hasUnsavedChanges = activeTab.hasUnsavedFileChanges,
                        diagnostics = uiState.diagnostics,
                        breakpoints = uiState.currentBreakpoints,
                        activeLine = uiState.activeExecutionLine,
                        activeSubExpression = uiState.activeSubExpression,
                        fontSizeSp = uiState.editorFontSizeSp,
                        wordWrap = uiState.preferences.wordWrap,
                        indentSpaces = uiState.preferences.indentSpaces,
                        autoCloseBrackets = uiState.preferences.autoCloseBrackets,
                        showDiagnosticsExpanded = uiState.showDiagnosticsExpanded,
                        onCodeChanged = viewModel::onCodeChanged,
                        onUndo = viewModel::undoCode,
                        onRedo = viewModel::redoCode,
                        onClearCode = viewModel::clearCode,
                        onSaveToFile = viewModel::saveActiveTabToFile,
                        onToggleBreakpoint = viewModel::toggleBreakpoint,
                        onToggleDiagnostics = viewModel::toggleDiagnosticsExpanded,
                        onAdjustFontSize = viewModel::adjustFontSize
                    )

                    PhoneWorkspaceTab.THEATRE -> ExecutionTheatrePanel(
                        snapshot = uiState.currentSnapshot,
                        language = uiState.language,
                        viewMode = uiState.theaterViewMode,
                        consoleEntries = uiState.sharedConsoleEntries,
                        isAwaitingInput = uiState.isAwaitingInput,
                        runtimeError = uiState.runtimeError,
                        isTerminalRunning = uiState.isTerminalRunning,
                        hasRun = uiState.hasUnconsumedTrace,
                        traceCompleted = uiState.traceCompleted,
                        showMemoryAddresses = uiState.preferences.showMemoryAddresses,
                        playbackSpeed = uiState.playbackSpeed,
                        onSelectViewMode = viewModel::selectTheaterViewMode,
                        onPlayClick = viewModel::togglePlayPause,
                        onStepForwardClick = viewModel::stepForward,
                        onRunTerminal = viewModel::runInTerminal,
                        onSubmitTerminalInput = viewModel::submitConsoleInput,
                        onClearTerminal = viewModel::clearTerminal
                    )

                    PhoneWorkspaceTab.CONSOLE -> InteractiveConsolePanel(
                        entries = uiState.sharedConsoleEntries,
                        isAwaitingInput = uiState.isAwaitingInput,
                        errorMessage = uiState.runtimeError,
                        isCollapsed = false,
                        showCollapseToggle = false,
                        onToggleCollapse = {},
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
