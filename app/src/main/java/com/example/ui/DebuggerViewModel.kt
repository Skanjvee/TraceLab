package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CodeFileManager
import com.example.data.SavedWorkspaceSession
import com.example.data.SettingsRepository
import com.example.data.UserPreferences
import com.example.data.WorkspaceRepository
import com.example.data.WorkspaceTab
import com.example.engine.CodeDiagnostic
import com.example.engine.CodeLanguage
import com.example.engine.CodeSample
import com.example.engine.ConsoleEntry
import com.example.engine.DiagnosticSeverity
import com.example.engine.ExecutionSnapshot
import com.example.engine.ExecutionStatus
import com.example.engine.RealtimeAnalyzer
import com.example.engine.SampleLibrary
import com.example.engine.StepInterpreter
import com.example.engine.StepKind
import com.example.ui.settings.SettingsActions
import com.example.ui.theme.EditorFontFamily
import com.example.ui.theme.StaticThemeStyle
import com.example.ui.theme.ThemePreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class PhoneWorkspaceTab {
    CODE,
    THEATRE,
    CONSOLE
}

enum class TheaterViewMode {
    THEATER,
    CALL_TREE,
    TERMINAL
}

data class DebuggerUiState(
    val tabs: List<WorkspaceTab> = defaultInitialTabs(),
    val activeTabId: String = "tab_cpp_default",
    val theaterViewMode: TheaterViewMode = TheaterViewMode.THEATER,
    val isConsoleCollapsed: Boolean = false,
    val isTerminalRunning: Boolean = false,
    val previousTerminalHistory: List<ConsoleEntry> = emptyList(),
    val diagnostics: List<CodeDiagnostic> = emptyList(),
    val snapshots: List<ExecutionSnapshot> = emptyList(),
    val currentStepIndex: Int = -1,
    val executionStatus: ExecutionStatus = ExecutionStatus.IDLE,
    val suppliedInputs: List<String> = emptyList(),
    val awaitingInputPrompt: String? = null,
    val traceCompleted: Boolean = false,
    val runtimeError: String? = null,
    val preferences: UserPreferences = UserPreferences(),
    val activePhoneTab: PhoneWorkspaceTab = PhoneWorkspaceTab.CODE,
    val showDiagnosticsExpanded: Boolean = false,
    val statusNotice: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false
) {
    val activeTab: WorkspaceTab
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    val language: CodeLanguage
        get() = activeTab.language

    val currentCode: String
        get() = activeTab.code

    val currentFileName: String
        get() = activeTab.title

    val currentBreakpoints: Set<Int>
        get() = activeTab.breakpoints

    val currentSnapshot: ExecutionSnapshot?
        get() = snapshots.getOrNull(currentStepIndex)

    val sharedConsoleEntries: List<ConsoleEntry>
        get() = if (previousTerminalHistory.isEmpty()) {
            currentSnapshot?.consoleEntries.orEmpty()
        } else {
            previousTerminalHistory + currentSnapshot?.consoleEntries.orEmpty()
        }

    val themePreference: ThemePreference
        get() = preferences.themePreference

    val playbackSpeed: Float
        get() = preferences.playbackSpeed

    val editorFontSizeSp: Int
        get() = preferences.editorFontSizeSp

    val isAwaitingInput: Boolean
        get() = executionStatus == ExecutionStatus.AWAITING_INPUT || awaitingInputPrompt != null

    val errorCount: Int
        get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }

    val warningCount: Int
        get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }

    /**
     * Automatically true only while actively playing in Theater / Call Tree.
     * Stays false when paused, awaiting input, idle, finished, errored, or in Terminal mode so the editor remains editable.
     */
    val isTracing: Boolean
        get() = theaterViewMode != TheaterViewMode.TERMINAL &&
            executionStatus == ExecutionStatus.PLAYING

    val activeExecutionLine: Int?
        get() = if (executionStatus != ExecutionStatus.IDLE && theaterViewMode != TheaterViewMode.TERMINAL) {
            currentSnapshot?.line
        } else {
            null
        }

    val activeSubExpression: String?
        get() = if (executionStatus != ExecutionStatus.IDLE && theaterViewMode != TheaterViewMode.TERMINAL) {
            currentSnapshot?.activeSubExpression
        } else {
            null
        }

    val hasUnconsumedTrace: Boolean
        get() = snapshots.isNotEmpty() && currentStepIndex >= 0
}

private fun defaultInitialTabs(): List<WorkspaceTab> = listOf(
    WorkspaceTab(
        id = "tab_cpp_default",
        title = CodeLanguage.CPP.fileName,
        language = CodeLanguage.CPP,
        code = SampleLibrary.defaultFor(CodeLanguage.CPP).code
    ),
    WorkspaceTab(
        id = "tab_java_default",
        title = CodeLanguage.JAVA.fileName,
        language = CodeLanguage.JAVA,
        code = SampleLibrary.defaultFor(CodeLanguage.JAVA).code
    ),
    WorkspaceTab(
        id = "tab_python_default",
        title = CodeLanguage.PYTHON.fileName,
        language = CodeLanguage.PYTHON,
        code = SampleLibrary.defaultFor(CodeLanguage.PYTHON).code
    )
)

class DebuggerViewModel(application: Application) : AndroidViewModel(application), SettingsActions {

    private val appContext = application.applicationContext
    private val settingsRepo = SettingsRepository(appContext)
    private val workspaceRepo = WorkspaceRepository(appContext)
    private val interpreter = StepInterpreter()

    private val _uiState = MutableStateFlow(loadInitialUiState())
    val uiState: StateFlow<DebuggerUiState> = _uiState.asStateFlow()

    private var analyzeJob: Job? = null
    private var playbackJob: Job? = null
    private var terminalRunJob: Job? = null
    private var persistJob: Job? = null
    private var noticeJob: Job? = null
    private var resumePlayingAfterInput = false

    private data class TabEditHistory(
        val undoStack: List<String> = emptyList(),
        val redoStack: List<String> = emptyList(),
        val lastEditTimeMs: Long = 0L
    )

    private val editHistories = mutableMapOf<String, TabEditHistory>()

    private fun historyFor(tabId: String): TabEditHistory =
        editHistories[tabId] ?: TabEditHistory()

    init {
        viewModelScope.launch {
            settingsRepo.preferencesFlow.collect { prefs ->
                _uiState.update { it.copy(preferences = prefs) }
            }
        }

        val initial = _uiState.value
        triggerRealtimeAnalysis(initial.currentCode, initial.language, immediate = true)

        // Restore mid-trace position or Terminal output if the user left off there
        val saved = workspaceRepo.loadSessionSync()
        if (saved != null && saved.wasTracing && saved.currentStepIndex >= 0) {
            restoreSavedTrace(
                code = initial.currentCode,
                language = initial.language,
                targetStepIndex = saved.currentStepIndex,
                inputs = saved.suppliedInputs
            )
        } else if (initial.theaterViewMode == TheaterViewMode.TERMINAL && initial.currentCode.isNotBlank()) {
            runInTerminal()
        }
    }

    private fun loadInitialUiState(): DebuggerUiState {
        val saved = workspaceRepo.loadSessionSync() ?: return DebuggerUiState()
        val viewMode = runCatching { TheaterViewMode.valueOf(saved.theaterViewMode) }
            .getOrDefault(TheaterViewMode.THEATER)
        val phoneTab = runCatching { PhoneWorkspaceTab.valueOf(saved.activePhoneTab) }
            .getOrDefault(PhoneWorkspaceTab.CODE)
        return DebuggerUiState(
            tabs = saved.tabs,
            activeTabId = saved.activeTabId,
            theaterViewMode = viewMode,
            activePhoneTab = phoneTab,
            suppliedInputs = saved.suppliedInputs
        )
    }

    private fun restoreSavedTrace(
        code: String,
        language: CodeLanguage,
        targetStepIndex: Int,
        inputs: List<String>
    ) {
        viewModelScope.launch {
            val trace = computeTrace(code, language, inputs)
            if (trace.snapshots.isEmpty()) return@launch
            val clampedIdx = targetStepIndex.coerceIn(0, trace.snapshots.lastIndex)
            val snap = trace.snapshots[clampedIdx]
            val status = resolveStatusForSnapshot(snap, clampedIdx, trace.snapshots.lastIndex, trace.awaitingInputPrompt)
            _uiState.update {
                it.copy(
                    suppliedInputs = inputs,
                    snapshots = trace.snapshots,
                    currentStepIndex = clampedIdx,
                    awaitingInputPrompt = if (snap.kind == StepKind.INPUT_WAIT) snap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = status,
                    isConsoleCollapsed = if (status == ExecutionStatus.AWAITING_INPUT) false else it.isConsoleCollapsed
                )
            }
        }
    }

    // ==================== MULTI-TAB MANAGEMENT ====================

    fun createNewTab(language: CodeLanguage) {
        stopPlayback()
        terminalRunJob?.cancel()
        val state = _uiState.value
        val newTitle = nextUntitledName(language, state.tabs)
        val newTab = WorkspaceTab(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            title = newTitle,
            language = language,
            code = starterCodeFor(language)
        )
        val shouldAutoRunTerminal = state.theaterViewMode == TheaterViewMode.TERMINAL
        val newHistory = historyFor(newTab.id)
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs + newTab,
                activeTabId = newTab.id,
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = newHistory.undoStack.isNotEmpty(),
                canRedo = newHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(newTab.code, newTab.language, immediate = true)
        schedulePersist(immediate = true)
        if (shouldAutoRunTerminal) {
            runInTerminal()
        }
    }

    fun selectTab(tabId: String) {
        val state = _uiState.value
        if (tabId == state.activeTabId) return
        val target = state.tabs.firstOrNull { it.id == tabId } ?: return
        stopPlayback()
        terminalRunJob?.cancel()
        val shouldAutoRunTerminal = state.theaterViewMode == TheaterViewMode.TERMINAL
        val targetHistory = historyFor(target.id)
        _uiState.update { s ->
            s.copy(
                activeTabId = target.id,
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = targetHistory.undoStack.isNotEmpty(),
                canRedo = targetHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(target.code, target.language, immediate = true)
        schedulePersist(immediate = true)
        if (shouldAutoRunTerminal) {
            runInTerminal()
        }
    }

    fun closeTab(tabId: String) {
        val state = _uiState.value
        if (state.tabs.size <= 1) return
        val idx = state.tabs.indexOfFirst { it.id == tabId }
        if (idx < 0) return

        val remaining = state.tabs.filterNot { it.id == tabId }
        val closingActive = state.activeTabId == tabId
        val nextActiveId = if (closingActive) {
            remaining[idx.coerceAtMost(remaining.lastIndex)].id
        } else {
            state.activeTabId
        }
        val nextActiveTab = remaining.first { it.id == nextActiveId }

        if (closingActive) {
            stopPlayback()
            terminalRunJob?.cancel()
        }

        editHistories.remove(tabId)
        val nextHistory = historyFor(nextActiveId)

        _uiState.update { s ->
            if (closingActive) {
                s.copy(
                    tabs = remaining,
                    activeTabId = nextActiveId,
                    isTerminalRunning = false,
                    previousTerminalHistory = emptyList(),
                    snapshots = emptyList(),
                    currentStepIndex = -1,
                    executionStatus = ExecutionStatus.IDLE,
                    suppliedInputs = emptyList(),
                    awaitingInputPrompt = null,
                    traceCompleted = false,
                    runtimeError = null,
                    canUndo = nextHistory.undoStack.isNotEmpty(),
                    canRedo = nextHistory.redoStack.isNotEmpty()
                )
            } else {
                s.copy(tabs = remaining)
            }
        }
        if (closingActive) {
            triggerRealtimeAnalysis(nextActiveTab.code, nextActiveTab.language, immediate = true)
            if (_uiState.value.theaterViewMode == TheaterViewMode.TERMINAL) {
                runInTerminal()
            }
        }
        schedulePersist(immediate = true)
    }

    // ==================== FILE OPEN & SAVE ====================

    fun openFileFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = CodeFileManager.readCodeFile(appContext, uri)
            result.onSuccess { opened ->
                stopPlayback()
                terminalRunJob?.cancel()
                val state = _uiState.value
                val existing = state.tabs.firstOrNull { it.fileUri == opened.uriString }
                val targetTab = if (existing != null) {
                    existing.copy(
                        title = opened.fileName,
                        language = opened.language,
                        code = opened.content,
                        hasUnsavedFileChanges = false
                    )
                } else {
                    WorkspaceTab(
                        id = "tab_${UUID.randomUUID().toString().take(8)}",
                        title = opened.fileName,
                        language = opened.language,
                        code = opened.content,
                        fileUri = opened.uriString,
                        hasUnsavedFileChanges = false
                    )
                }

                val updatedTabs = if (existing != null) {
                    state.tabs.map { if (it.id == existing.id) targetTab else it }
                } else {
                    state.tabs + targetTab
                }

                val shouldAutoRunTerminal = state.theaterViewMode == TheaterViewMode.TERMINAL
                editHistories.remove(targetTab.id)
                _uiState.update { s ->
                    s.copy(
                        tabs = updatedTabs,
                        activeTabId = targetTab.id,
                        isTerminalRunning = false,
                        previousTerminalHistory = emptyList(),
                        snapshots = emptyList(),
                        currentStepIndex = -1,
                        executionStatus = ExecutionStatus.IDLE,
                        suppliedInputs = emptyList(),
                        awaitingInputPrompt = null,
                        traceCompleted = false,
                        runtimeError = null,
                        activePhoneTab = PhoneWorkspaceTab.CODE,
                        canUndo = false,
                        canRedo = false
                    )
                }
                triggerRealtimeAnalysis(targetTab.code, targetTab.language, immediate = true)
                schedulePersist(immediate = true)
                showNotice("Opened ${opened.fileName}")
                if (shouldAutoRunTerminal) {
                    runInTerminal()
                }
            }.onFailure { err ->
                showNotice(err.message ?: "Could not open file")
            }
        }
    }

    fun saveActiveTabToFile() {
        val tab = _uiState.value.activeTab
        saveTabToExistingFile(tab.id)
    }

    fun saveTabToExistingFile(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val uriString = tab.fileUri ?: return
        viewModelScope.launch {
            val result = CodeFileManager.saveCodeFile(appContext, uriString, tab.code)
            result.onSuccess {
                _uiState.update { s ->
                    s.copy(
                        tabs = s.tabs.map {
                            if (it.id == tab.id) it.copy(hasUnsavedFileChanges = false) else it
                        }
                    )
                }
                schedulePersist(immediate = true)
                showNotice("Saved ${tab.title}")
            }.onFailure { err ->
                showNotice(err.message ?: "Could not save ${tab.title}")
            }
        }
    }

    fun saveTabToNewUri(tabId: String, uri: Uri) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        viewModelScope.launch {
            val result = CodeFileManager.saveNewCodeFile(appContext, uri, tab.code)
            result.onSuccess { savedFileName ->
                _uiState.update { s ->
                    s.copy(
                        tabs = s.tabs.map {
                            if (it.id == tab.id) {
                                it.copy(
                                    title = savedFileName,
                                    fileUri = uri.toString(),
                                    hasUnsavedFileChanges = false
                                )
                            } else it
                        }
                    )
                }
                schedulePersist(immediate = true)
                showNotice("Saved $savedFileName")
            }.onFailure { err ->
                showNotice(err.message ?: "Could not save file")
            }
        }
    }

    fun renameTab(tabId: String, rawTitle: String) {
        val trimmed = rawTitle.trim()
        if (trimmed.isEmpty()) return
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val defaultExt = when (tab.language) {
            CodeLanguage.CPP -> "cpp"
            CodeLanguage.JAVA -> "java"
            CodeLanguage.PYTHON -> "py"
        }
        val finalTitle = if ('.' in trimmed) trimmed else "$trimmed.$defaultExt"
        if (finalTitle == tab.title) return

        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map {
                    if (it.id == tabId) it.copy(title = finalTitle) else it
                }
            )
        }
        schedulePersist(immediate = true)
        showNotice("Renamed to $finalTitle")
    }

    fun duplicateTab(tabId: String) {
        val state = _uiState.value
        val sourceIdx = state.tabs.indexOfFirst { it.id == tabId }
        if (sourceIdx < 0) return
        val source = state.tabs[sourceIdx]

        stopPlayback()
        terminalRunJob?.cancel()

        val copyTitle = nextDuplicateName(source.title, state.tabs)
        val duplicatedTab = WorkspaceTab(
            id = "tab_${UUID.randomUUID().toString().take(8)}",
            title = copyTitle,
            language = source.language,
            code = source.code,
            breakpoints = source.breakpoints,
            fileUri = null,
            hasUnsavedFileChanges = false
        )
        val updatedTabs = state.tabs.toMutableList().apply {
            add(sourceIdx + 1, duplicatedTab)
        }
        val shouldAutoRunTerminal = state.theaterViewMode == TheaterViewMode.TERMINAL
        _uiState.update { s ->
            s.copy(
                tabs = updatedTabs,
                activeTabId = duplicatedTab.id,
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = false,
                canRedo = false
            )
        }
        triggerRealtimeAnalysis(duplicatedTab.code, duplicatedTab.language, immediate = true)
        schedulePersist(immediate = true)
        showNotice("Duplicated as $copyTitle")
        if (shouldAutoRunTerminal) {
            runInTerminal()
        }
    }

    fun moveTab(fromIndex: Int, toIndex: Int) {
        val state = _uiState.value
        if (fromIndex !in state.tabs.indices || toIndex !in state.tabs.indices || fromIndex == toIndex) return
        val reordered = state.tabs.toMutableList().apply {
            val item = removeAt(fromIndex)
            add(toIndex, item)
        }
        _uiState.update { it.copy(tabs = reordered) }
        schedulePersist(immediate = false)
    }

    private fun nextDuplicateName(sourceTitle: String, existing: List<WorkspaceTab>): String {
        val existingTitles = existing.map { it.title }.toSet()
        val dotIdx = sourceTitle.lastIndexOf('.')
        val base = if (dotIdx > 0) sourceTitle.substring(0, dotIdx) else sourceTitle
        val ext = if (dotIdx > 0) sourceTitle.substring(dotIdx) else ""
        val firstCandidate = "${base}_copy$ext"
        if (firstCandidate !in existingTitles) return firstCandidate
        var counter = 2
        while ("${base}_copy$counter$ext" in existingTitles) {
            counter++
        }
        return "${base}_copy$counter$ext"
    }

    fun dismissNotice() {
        noticeJob?.cancel()
        _uiState.update { it.copy(statusNotice = null) }
    }

    private fun showNotice(message: String) {
        noticeJob?.cancel()
        _uiState.update { it.copy(statusNotice = message) }
        noticeJob = viewModelScope.launch {
            delay(2800L)
            _uiState.update { it.copy(statusNotice = null) }
        }
    }

    // ==================== CODE EDITING & ANALYSIS ====================

    fun loadSample(sample: CodeSample) {
        stopPlayback()
        terminalRunJob?.cancel()
        val activeTab = _uiState.value.activeTab
        val updatedHistory = recordUndoSnapshot(
            tabId = activeTab.id,
            previousCode = activeTab.code,
            newCode = sample.code,
            forceSnapshot = true
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeTab.id) {
                        tab.copy(
                            language = sample.language,
                            code = sample.code,
                            hasUnsavedFileChanges = tab.fileUri != null
                        )
                    } else tab
                },
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = updatedHistory.undoStack.isNotEmpty(),
                canRedo = updatedHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(sample.code, sample.language, immediate = true)
        schedulePersist(immediate = true)
    }

    fun onCodeChanged(newCode: String) {
        stopPlayback()
        val activeTab = _uiState.value.activeTab
        if (newCode == activeTab.code) return
        val updatedHistory = recordUndoSnapshot(
            tabId = activeTab.id,
            previousCode = activeTab.code,
            newCode = newCode,
            forceSnapshot = false
        )
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeTab.id) {
                        tab.copy(
                            code = newCode,
                            hasUnsavedFileChanges = tab.fileUri != null
                        )
                    } else tab
                },
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = updatedHistory.undoStack.isNotEmpty(),
                canRedo = updatedHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(newCode, activeTab.language, immediate = false)
        schedulePersist(immediate = false)
    }

    fun undoCode() {
        val state = _uiState.value
        if (state.isTracing) return
        val activeTab = state.activeTab
        val history = historyFor(activeTab.id)
        if (history.undoStack.isEmpty()) return

        stopPlayback()
        terminalRunJob?.cancel()
        val restoredCode = history.undoStack.last()
        val updatedHistory = TabEditHistory(
            undoStack = history.undoStack.dropLast(1),
            redoStack = (history.redoStack + activeTab.code).takeLast(100),
            lastEditTimeMs = 0L
        )
        editHistories[activeTab.id] = updatedHistory

        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { tab ->
                    if (tab.id == activeTab.id) {
                        tab.copy(
                            code = restoredCode,
                            hasUnsavedFileChanges = tab.fileUri != null
                        )
                    } else tab
                },
                isTerminalRunning = false,
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = updatedHistory.undoStack.isNotEmpty(),
                canRedo = updatedHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(restoredCode, activeTab.language, immediate = true)
        schedulePersist(immediate = true)
    }

    fun redoCode() {
        val state = _uiState.value
        if (state.isTracing) return
        val activeTab = state.activeTab
        val history = historyFor(activeTab.id)
        if (history.redoStack.isEmpty()) return

        stopPlayback()
        terminalRunJob?.cancel()
        val restoredCode = history.redoStack.last()
        val updatedHistory = TabEditHistory(
            undoStack = (history.undoStack + activeTab.code).takeLast(100),
            redoStack = history.redoStack.dropLast(1),
            lastEditTimeMs = 0L
        )
        editHistories[activeTab.id] = updatedHistory

        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { tab ->
                    if (tab.id == activeTab.id) {
                        tab.copy(
                            code = restoredCode,
                            hasUnsavedFileChanges = tab.fileUri != null
                        )
                    } else tab
                },
                isTerminalRunning = false,
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = updatedHistory.undoStack.isNotEmpty(),
                canRedo = updatedHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis(restoredCode, activeTab.language, immediate = true)
        schedulePersist(immediate = true)
    }

    private fun recordUndoSnapshot(
        tabId: String,
        previousCode: String,
        newCode: String,
        forceSnapshot: Boolean
    ): TabEditHistory {
        val current = historyFor(tabId)
        if (previousCode == newCode) return current
        val now = System.currentTimeMillis()
        val lengthDelta = kotlin.math.abs(newCode.length - previousCode.length)
        val isBoundaryChar = newCode.length == previousCode.length + 1 &&
            (newCode.endsWith("\n") || newCode.endsWith(" "))
        val shouldPush = forceSnapshot ||
            current.undoStack.isEmpty() ||
            (now - current.lastEditTimeMs) > 650L ||
            lengthDelta > 1 ||
            isBoundaryChar

        val nextUndo = if (shouldPush) {
            (current.undoStack + previousCode).takeLast(100)
        } else {
            current.undoStack
        }
        val updated = TabEditHistory(
            undoStack = nextUndo,
            redoStack = emptyList(),
            lastEditTimeMs = if (forceSnapshot) 0L else now
        )
        editHistories[tabId] = updated
        return updated
    }

    fun clearCode() {
        stopPlayback()
        terminalRunJob?.cancel()
        val activeTab = _uiState.value.activeTab
        val updatedHistory = if (activeTab.code.isNotEmpty()) {
            recordUndoSnapshot(
                tabId = activeTab.id,
                previousCode = activeTab.code,
                newCode = "",
                forceSnapshot = true
            )
        } else {
            historyFor(activeTab.id)
        }
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeTab.id) {
                        tab.copy(
                            code = "",
                            hasUnsavedFileChanges = tab.fileUri != null
                        )
                    } else tab
                },
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null,
                canUndo = updatedHistory.undoStack.isNotEmpty(),
                canRedo = updatedHistory.redoStack.isNotEmpty()
            )
        }
        triggerRealtimeAnalysis("", activeTab.language, immediate = true)
        schedulePersist(immediate = true)
    }

    fun toggleConsoleCollapsed() {
        _uiState.update { it.copy(isConsoleCollapsed = !it.isConsoleCollapsed) }
    }

    fun selectTheaterViewMode(mode: TheaterViewMode) {
        if (mode == TheaterViewMode.TERMINAL) {
            stopPlayback()
        }
        _uiState.update { it.copy(theaterViewMode = mode) }
        schedulePersist(immediate = true)
        if (mode == TheaterViewMode.TERMINAL) {
            val state = _uiState.value
            if (state.snapshots.isEmpty() && state.currentCode.isNotBlank()) {
                runInTerminal()
            }
        }
    }

    fun runInTerminal() {
        stopPlayback()
        terminalRunJob?.cancel()
        val state = _uiState.value
        val preservedHistory = if (!state.preferences.clearOutputOnRun) {
            state.sharedConsoleEntries.mapIndexed { idx, entry ->
                entry.copy(id = -(idx + 1))
            }
        } else {
            emptyList()
        }
        _uiState.update {
            it.copy(
                isTerminalRunning = true,
                previousTerminalHistory = preservedHistory,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                runtimeError = null
            )
        }
        terminalRunJob = viewModelScope.launch {
            val trace = computeTrace(state.currentCode, state.language, emptyList())
            val lastIdx = trace.snapshots.lastIndex
            val lastSnap = trace.snapshots.getOrNull(lastIdx)
            val status = resolveStatusForSnapshot(
                lastSnap,
                lastIdx,
                lastIdx,
                trace.awaitingInputPrompt
            )
            _uiState.update { s ->
                s.copy(
                    isTerminalRunning = false,
                    suppliedInputs = emptyList(),
                    snapshots = trace.snapshots,
                    currentStepIndex = lastIdx,
                    awaitingInputPrompt = if (lastSnap?.kind == StepKind.INPUT_WAIT) lastSnap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = status
                )
            }
            schedulePersist(immediate = true)
        }
    }

    fun clearTerminal() {
        terminalRunJob?.cancel()
        resetExecution()
    }

    fun toggleBreakpoint(line: Int) {
        val activeId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == activeId) {
                        val updated = if (line in tab.breakpoints) tab.breakpoints - line else tab.breakpoints + line
                        tab.copy(breakpoints = updated)
                    } else tab
                }
            )
        }
        schedulePersist(immediate = true)
    }

    fun selectPhoneTab(tab: PhoneWorkspaceTab) {
        _uiState.update { it.copy(activePhoneTab = tab) }
        schedulePersist(immediate = true)
    }

    fun toggleDiagnosticsExpanded() {
        _uiState.update { it.copy(showDiagnosticsExpanded = !it.showDiagnosticsExpanded) }
    }

    // ==================== SETTINGS ACTIONS (LIVE REACTIVE) ====================

    override fun setTheme(theme: ThemePreference) {
        _uiState.update { it.copy(preferences = it.preferences.copy(themePreference = theme)) }
        viewModelScope.launch { settingsRepo.setTheme(theme) }
    }

    override fun setDynamicColor(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(dynamicColor = enabled)) }
        viewModelScope.launch { settingsRepo.setDynamicColor(enabled) }
    }

    override fun setStaticThemeStyle(style: StaticThemeStyle) {
        _uiState.update { it.copy(preferences = it.preferences.copy(staticThemeStyle = style)) }
        viewModelScope.launch { settingsRepo.setStaticThemeStyle(style) }
    }

    override fun setEditorFontSize(sizeSp: Int) {
        val clamped = sizeSp.coerceIn(11, 20)
        _uiState.update { it.copy(preferences = it.preferences.copy(editorFontSizeSp = clamped)) }
        viewModelScope.launch { settingsRepo.setEditorFontSize(clamped) }
    }

    override fun setEditorFontFamily(family: EditorFontFamily) {
        _uiState.update { it.copy(preferences = it.preferences.copy(editorFontFamily = family)) }
        viewModelScope.launch { settingsRepo.setEditorFontFamily(family) }
    }

    override fun setWordWrap(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(wordWrap = enabled)) }
        viewModelScope.launch { settingsRepo.setWordWrap(enabled) }
    }

    override fun setIndentSpaces(spaces: Int) {
        val normalized = if (spaces == 2) 2 else 4
        _uiState.update { it.copy(preferences = it.preferences.copy(indentSpaces = normalized)) }
        viewModelScope.launch { settingsRepo.setIndentSpaces(normalized) }
    }

    override fun setAutoCloseBrackets(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(autoCloseBrackets = enabled)) }
        viewModelScope.launch { settingsRepo.setAutoCloseBrackets(enabled) }
    }

    override fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _uiState.update { it.copy(preferences = it.preferences.copy(playbackSpeed = clamped)) }
        viewModelScope.launch { settingsRepo.setPlaybackSpeed(clamped) }
    }

    override fun setSmoothAnimations(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(smoothAnimations = enabled)) }
        viewModelScope.launch { settingsRepo.setSmoothAnimations(enabled) }
    }

    override fun setShowMemoryAddresses(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(showMemoryAddresses = enabled)) }
        viewModelScope.launch { settingsRepo.setShowMemoryAddresses(enabled) }
    }

    override fun setShowStepNarration(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(showStepNarration = enabled)) }
        viewModelScope.launch { settingsRepo.setShowStepNarration(enabled) }
    }

    override fun setExecutionStepLimit(limit: Int) {
        _uiState.update { it.copy(preferences = it.preferences.copy(executionStepLimit = limit)) }
        viewModelScope.launch { settingsRepo.setExecutionStepLimit(limit) }
    }

    override fun setClearOutputOnRun(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(clearOutputOnRun = enabled)) }
        viewModelScope.launch { settingsRepo.setClearOutputOnRun(enabled) }
    }

    override fun setAutoHideLeftConsole(enabled: Boolean) {
        _uiState.update { it.copy(preferences = it.preferences.copy(autoHideLeftConsole = enabled)) }
        viewModelScope.launch { settingsRepo.setAutoHideLeftConsole(enabled) }
    }

    override fun resetSettings() {
        _uiState.update { it.copy(preferences = UserPreferences()) }
        viewModelScope.launch { settingsRepo.resetToDefaults() }
        showNotice("Settings restored to defaults")
    }

    fun adjustFontSize(delta: Int) {
        setEditorFontSize(_uiState.value.editorFontSizeSp + delta)
    }

    // ==================== STEP-BY-STEP PLAYBACK ====================

    fun skipToStart() {
        stopPlayback()
        val state = _uiState.value
        if (state.snapshots.isEmpty()) return
        if (state.currentStepIndex > 0) {
            applyStepIndex(0, playing = false)
        } else {
            resetExecution()
        }
    }

    fun skipToEnd() {
        stopPlayback()
        val state = _uiState.value
        if (state.snapshots.isEmpty()) {
            viewModelScope.launch {
                val trace = computeTrace(state.currentCode, state.language, emptyList())
                val lastIdx = trace.snapshots.lastIndex
                val lastSnap = trace.snapshots.getOrNull(lastIdx)
                val status = resolveStatusForSnapshot(lastSnap, lastIdx, lastIdx, trace.awaitingInputPrompt)
                _uiState.update {
                    it.copy(
                        suppliedInputs = emptyList(),
                        snapshots = trace.snapshots,
                        currentStepIndex = lastIdx,
                        awaitingInputPrompt = if (lastSnap?.kind == StepKind.INPUT_WAIT) lastSnap.awaitingInputPrompt else null,
                        traceCompleted = trace.completed,
                        runtimeError = trace.errorMessage,
                        executionStatus = status,
                        isConsoleCollapsed = if (status == ExecutionStatus.AWAITING_INPUT) false else it.isConsoleCollapsed
                    )
                }
                schedulePersist(immediate = true)
            }
            return
        }
        applyStepIndex(state.snapshots.lastIndex, playing = false)
    }

    fun resetExecution() {
        stopPlayback()
        terminalRunJob?.cancel()
        _uiState.update {
            it.copy(
                isTerminalRunning = false,
                previousTerminalHistory = emptyList(),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
        schedulePersist(immediate = true)
    }

    fun stepForward() {
        stopPlayback()
        val state = _uiState.value
        if (state.snapshots.isEmpty()) {
            buildTraceAndStart(autoPlay = false)
            return
        }
        val nextIdx = state.currentStepIndex + 1
        if (nextIdx < state.snapshots.size) {
            applyStepIndex(nextIdx, playing = false)
        }
    }

    fun stepBackward() {
        stopPlayback()
        val state = _uiState.value
        if (state.currentStepIndex > 0) {
            applyStepIndex(state.currentStepIndex - 1, playing = false)
        }
    }

    fun togglePlayPause() {
        val state = _uiState.value
        if (state.executionStatus == ExecutionStatus.PLAYING) {
            stopPlayback()
            _uiState.update { it.copy(executionStatus = ExecutionStatus.PAUSED) }
            schedulePersist(immediate = true)
            return
        }
        if (state.snapshots.isEmpty() || state.executionStatus == ExecutionStatus.FINISHED || state.executionStatus == ExecutionStatus.ERROR) {
            buildTraceAndStart(autoPlay = true)
            return
        }
        if (state.executionStatus == ExecutionStatus.AWAITING_INPUT) {
            _uiState.update { it.copy(activePhoneTab = PhoneWorkspaceTab.CONSOLE) }
            return
        }
        startPlaybackLoop()
    }

    fun submitConsoleInput(rawInput: String) {
        val state = _uiState.value
        val updatedInputs = state.suppliedInputs + rawInput
        val isTerminalMode = state.theaterViewMode == TheaterViewMode.TERMINAL
        val wasWaitingStep = state.currentStepIndex.coerceAtLeast(0)
        val shouldResumePlay = !isTerminalMode && resumePlayingAfterInput && state.executionStatus == ExecutionStatus.AWAITING_INPUT
        resumePlayingAfterInput = false

        terminalRunJob?.cancel()
        val job = viewModelScope.launch {
            val trace = computeTrace(state.currentCode, state.language, updatedInputs)
            val nextStep = if (isTerminalMode) {
                trace.snapshots.lastIndex
            } else {
                wasWaitingStep.coerceAtMost(trace.snapshots.lastIndex.coerceAtLeast(0))
            }
            _uiState.update { s ->
                val snap = trace.snapshots.getOrNull(nextStep)
                val newStatus = resolveStatusForSnapshot(snap, nextStep, trace.snapshots.lastIndex, trace.awaitingInputPrompt)
                s.copy(
                    isTerminalRunning = false,
                    suppliedInputs = updatedInputs,
                    snapshots = trace.snapshots,
                    currentStepIndex = nextStep,
                    awaitingInputPrompt = if (snap?.kind == StepKind.INPUT_WAIT) snap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = newStatus,
                    isConsoleCollapsed = if (newStatus == ExecutionStatus.AWAITING_INPUT) false else s.isConsoleCollapsed
                )
            }
            schedulePersist(immediate = true)
            if (shouldResumePlay && _uiState.value.executionStatus == ExecutionStatus.PAUSED) {
                startPlaybackLoop()
            }
        }
        if (isTerminalMode) {
            terminalRunJob = job
        }
    }

    private fun buildTraceAndStart(autoPlay: Boolean) {
        stopPlayback()
        val state = _uiState.value
        viewModelScope.launch {
            val trace = computeTrace(state.currentCode, state.language, emptyList())
            val firstIdx = if (trace.snapshots.isNotEmpty()) 0 else -1
            val firstSnap = trace.snapshots.getOrNull(firstIdx)
            val status = resolveStatusForSnapshot(
                firstSnap,
                firstIdx,
                trace.snapshots.lastIndex,
                trace.awaitingInputPrompt
            )
            resumePlayingAfterInput = autoPlay && status == ExecutionStatus.AWAITING_INPUT
            _uiState.update {
                it.copy(
                    suppliedInputs = emptyList(),
                    snapshots = trace.snapshots,
                    currentStepIndex = firstIdx,
                    awaitingInputPrompt = if (firstSnap?.kind == StepKind.INPUT_WAIT) firstSnap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = if (autoPlay && status == ExecutionStatus.PAUSED) ExecutionStatus.PLAYING else status,
                    isConsoleCollapsed = if (status == ExecutionStatus.AWAITING_INPUT) false else it.isConsoleCollapsed
                )
            }
            schedulePersist(immediate = true)
            if (autoPlay && _uiState.value.executionStatus == ExecutionStatus.PLAYING) {
                startPlaybackLoop()
            }
        }
    }

    private fun startPlaybackLoop() {
        stopPlayback()
        _uiState.update { it.copy(executionStatus = ExecutionStatus.PLAYING) }
        playbackJob = viewModelScope.launch {
            while (true) {
                val state = _uiState.value
                val delayMs = (950L / state.playbackSpeed).toLong().coerceIn(180L, 2600L)
                delay(delayMs)
                val latest = _uiState.value
                if (latest.executionStatus != ExecutionStatus.PLAYING) break
                val nextIdx = latest.currentStepIndex + 1
                if (nextIdx >= latest.snapshots.size) {
                    _uiState.update { it.copy(executionStatus = ExecutionStatus.FINISHED) }
                    schedulePersist(immediate = true)
                    break
                }
                val nextSnap = latest.snapshots[nextIdx]
                val hitBreakpoint = nextSnap.line in latest.currentBreakpoints &&
                    nextSnap.line != latest.currentSnapshot?.line

                if (nextSnap.kind == StepKind.INPUT_WAIT) {
                    resumePlayingAfterInput = true
                    applyStepIndex(nextIdx, playing = false)
                    break
                } else if (hitBreakpoint || nextSnap.kind == StepKind.FINISHED || nextSnap.kind == StepKind.ERROR) {
                    applyStepIndex(nextIdx, playing = false)
                    break
                } else {
                    applyStepIndex(nextIdx, playing = true)
                }
            }
        }
    }

    private fun applyStepIndex(index: Int, playing: Boolean) {
        _uiState.update { state ->
            val snap = state.snapshots.getOrNull(index)
            val baseStatus = resolveStatusForSnapshot(
                snap,
                index,
                state.snapshots.lastIndex,
                snap?.awaitingInputPrompt
            )
            val finalStatus = if (playing && baseStatus == ExecutionStatus.PAUSED) {
                ExecutionStatus.PLAYING
            } else {
                baseStatus
            }
            state.copy(
                currentStepIndex = index,
                executionStatus = finalStatus,
                awaitingInputPrompt = if (snap?.kind == StepKind.INPUT_WAIT) snap.awaitingInputPrompt else null,
                isConsoleCollapsed = if (finalStatus == ExecutionStatus.AWAITING_INPUT) false else state.isConsoleCollapsed
            )
        }
        if (!playing) {
            schedulePersist(immediate = true)
        }
    }

    private fun resolveStatusForSnapshot(
        snap: ExecutionSnapshot?,
        index: Int,
        lastIndex: Int,
        awaitingPrompt: String?
    ): ExecutionStatus {
        if (snap == null) return ExecutionStatus.IDLE
        return when (snap.kind) {
            StepKind.ERROR -> ExecutionStatus.ERROR
            StepKind.INPUT_WAIT -> ExecutionStatus.AWAITING_INPUT
            StepKind.FINISHED -> ExecutionStatus.FINISHED
            else -> if (index >= lastIndex && awaitingPrompt != null) {
                ExecutionStatus.AWAITING_INPUT
            } else {
                ExecutionStatus.PAUSED
            }
        }
    }

    private suspend fun computeTrace(
        code: String,
        language: CodeLanguage,
        inputs: List<String>
    ) = withContext(Dispatchers.Default) {
        val limit = _uiState.value.preferences.executionStepLimit
        interpreter.executeTrace(code, language, inputs, maxStepsLimit = limit)
    }

    private fun triggerRealtimeAnalysis(code: String, language: CodeLanguage, immediate: Boolean) {
        analyzeJob?.cancel()
        analyzeJob = viewModelScope.launch {
            if (!immediate) delay(180L)
            val result = withContext(Dispatchers.Default) {
                RealtimeAnalyzer.analyze(code, language)
            }
            _uiState.update { it.copy(diagnostics = result) }
        }
    }

    private fun stopPlayback() {
        playbackJob?.cancel()
        playbackJob = null
        resumePlayingAfterInput = false
    }

    // ==================== SESSION PERSISTENCE ====================

    fun saveSessionNow() {
        persistJob?.cancel()
        workspaceRepo.saveSessionSync(buildSavedSession(_uiState.value))
    }

    private fun schedulePersist(immediate: Boolean) {
        persistJob?.cancel()
        val snapshot = buildSavedSession(_uiState.value)
        persistJob = viewModelScope.launch {
            if (!immediate) delay(250L)
            workspaceRepo.saveSession(snapshot)
        }
    }

    private fun buildSavedSession(state: DebuggerUiState): SavedWorkspaceSession =
        SavedWorkspaceSession(
            tabs = state.tabs,
            activeTabId = state.activeTabId,
            theaterViewMode = state.theaterViewMode.name,
            activePhoneTab = state.activePhoneTab.name,
            currentStepIndex = state.currentStepIndex,
            suppliedInputs = state.suppliedInputs,
            wasTracing = state.snapshots.isNotEmpty() && state.currentStepIndex >= 0 && state.executionStatus != ExecutionStatus.IDLE
        )

    private fun nextUntitledName(language: CodeLanguage, existing: List<WorkspaceTab>): String {
        val existingTitles = existing.map { it.title }.toSet()
        val (base, ext) = when (language) {
            CodeLanguage.CPP -> "main" to "cpp"
            CodeLanguage.JAVA -> "Main" to "java"
            CodeLanguage.PYTHON -> "main" to "py"
        }
        val first = "$base.$ext"
        if (first !in existingTitles) return first
        var counter = 2
        while ("$base$counter.$ext" in existingTitles) {
            counter++
        }
        return "$base$counter.$ext"
    }

    private fun starterCodeFor(language: CodeLanguage): String = when (language) {
        CodeLanguage.CPP -> """
            #include <iostream>
            using namespace std;

            int main() {
                cout << "Hello, C++!" << endl;
                return 0;
            }
        """.trimIndent()
        CodeLanguage.JAVA -> """
            public class Main {
                public static void main(String[] args) {
                    System.out.println("Hello, Java!");
                }
            }
        """.trimIndent()
        CodeLanguage.PYTHON -> """
            print("Hello, Python!")
        """.trimIndent()
    }
}
