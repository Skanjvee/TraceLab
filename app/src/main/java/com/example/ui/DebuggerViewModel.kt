package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.engine.CodeDiagnostic
import com.example.engine.CodeLanguage
import com.example.engine.CodeSample
import com.example.engine.DiagnosticSeverity
import com.example.engine.ExecutionSnapshot
import com.example.engine.ExecutionStatus
import com.example.engine.RealtimeAnalyzer
import com.example.engine.SampleLibrary
import com.example.engine.StepInterpreter
import com.example.engine.StepKind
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

enum class PhoneWorkspaceTab {
    CODE,
    THEATRE,
    CONSOLE
}

enum class TheaterViewMode {
    THEATER,
    CALL_TREE
}

data class DebuggerUiState(
    val language: CodeLanguage = CodeLanguage.CPP,
    val codeByLanguage: Map<CodeLanguage, String> = mapOf(
        CodeLanguage.PYTHON to SampleLibrary.defaultFor(CodeLanguage.PYTHON).code,
        CodeLanguage.CPP to SampleLibrary.defaultFor(CodeLanguage.CPP).code,
        CodeLanguage.JAVA to SampleLibrary.defaultFor(CodeLanguage.JAVA).code
    ),
    val activeSampleTitle: String = SampleLibrary.defaultFor(CodeLanguage.CPP).title,
    val theaterViewMode: TheaterViewMode = TheaterViewMode.THEATER,
    val diagnostics: List<CodeDiagnostic> = emptyList(),
    val breakpointsByLanguage: Map<CodeLanguage, Set<Int>> = emptyMap(),
    val snapshots: List<ExecutionSnapshot> = emptyList(),
    val currentStepIndex: Int = -1,
    val executionStatus: ExecutionStatus = ExecutionStatus.IDLE,
    val suppliedInputs: List<String> = emptyList(),
    val awaitingInputPrompt: String? = null,
    val traceCompleted: Boolean = false,
    val runtimeError: String? = null,
    val playbackSpeed: Float = 1.0f,
    val themePreference: ThemePreference = ThemePreference.LIGHT,
    val editorFontSizeSp: Int = 14,
    val activePhoneTab: PhoneWorkspaceTab = PhoneWorkspaceTab.CODE,
    val showDiagnosticsExpanded: Boolean = false
) {
    val currentCode: String
        get() = codeByLanguage[language].orEmpty()

    val currentBreakpoints: Set<Int>
        get() = breakpointsByLanguage[language].orEmpty()

    val currentSnapshot: ExecutionSnapshot?
        get() = snapshots.getOrNull(currentStepIndex)

    val errorCount: Int
        get() = diagnostics.count { it.severity == DiagnosticSeverity.ERROR }

    val warningCount: Int
        get() = diagnostics.count { it.severity == DiagnosticSeverity.WARNING }

    /**
     * Automatically true while actively tracing (playing, paused mid-trace, or waiting for stdin).
     * Automatically false when idle, finished, or stopped on error — unlocking the editor seamlessly.
     */
    val isTracing: Boolean
        get() = executionStatus == ExecutionStatus.PLAYING ||
            executionStatus == ExecutionStatus.PAUSED ||
            executionStatus == ExecutionStatus.AWAITING_INPUT

    val activeExecutionLine: Int?
        get() = if (executionStatus != ExecutionStatus.IDLE) currentSnapshot?.line else null

    val activeSubExpression: String?
        get() = if (executionStatus != ExecutionStatus.IDLE) currentSnapshot?.activeSubExpression else null

    val hasUnconsumedTrace: Boolean
        get() = snapshots.isNotEmpty() && currentStepIndex >= 0
}

class DebuggerViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application.applicationContext)
    private val interpreter = StepInterpreter()

    private val _uiState = MutableStateFlow(DebuggerUiState())
    val uiState: StateFlow<DebuggerUiState> = _uiState.asStateFlow()

    private var analyzeJob: Job? = null
    private var playbackJob: Job? = null
    private var resumePlayingAfterInput = false

    init {
        viewModelScope.launch {
            settingsRepo.preferencesFlow.collect { prefs ->
                _uiState.update {
                    it.copy(
                        themePreference = prefs.themePreference,
                        playbackSpeed = prefs.playbackSpeed.coerceIn(0.25f, 4.0f),
                        editorFontSizeSp = prefs.editorFontSizeSp
                    )
                }
            }
        }
        triggerRealtimeAnalysis(_uiState.value.currentCode, _uiState.value.language, immediate = true)
    }

    fun selectLanguage(language: CodeLanguage) {
        if (language == _uiState.value.language) return
        stopPlayback()
        _uiState.update { state ->
            val defaultTitle = SampleLibrary.forLanguage(language)
                .firstOrNull { it.code == state.codeByLanguage[language] }?.title
                ?: "${language.displayName} Scratchpad"
            state.copy(
                language = language,
                activeSampleTitle = defaultTitle,
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
        triggerRealtimeAnalysis(_uiState.value.currentCode, language, immediate = true)
    }

    fun loadSample(sample: CodeSample) {
        stopPlayback()
        _uiState.update { state ->
            state.copy(
                language = sample.language,
                codeByLanguage = state.codeByLanguage + (sample.language to sample.code),
                activeSampleTitle = sample.title,
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
        triggerRealtimeAnalysis(sample.code, sample.language, immediate = true)
    }

    fun onCodeChanged(newCode: String) {
        stopPlayback()
        val lang = _uiState.value.language
        _uiState.update { state ->
            state.copy(
                codeByLanguage = state.codeByLanguage + (lang to newCode),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
        triggerRealtimeAnalysis(newCode, lang, immediate = false)
    }

    fun clearCode() {
        stopPlayback()
        resumePlayingAfterInput = false
        val lang = _uiState.value.language
        _uiState.update { state ->
            state.copy(
                codeByLanguage = state.codeByLanguage + (lang to ""),
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
        triggerRealtimeAnalysis("", lang, immediate = true)
    }

    fun selectTheaterViewMode(mode: TheaterViewMode) {
        _uiState.update { it.copy(theaterViewMode = mode) }
    }

    fun toggleBreakpoint(line: Int) {
        val lang = _uiState.value.language
        _uiState.update { state ->
            val current = state.breakpointsByLanguage[lang].orEmpty()
            val updated = if (line in current) current - line else current + line
            state.copy(breakpointsByLanguage = state.breakpointsByLanguage + (lang to updated))
        }
    }

    fun selectPhoneTab(tab: PhoneWorkspaceTab) {
        _uiState.update { it.copy(activePhoneTab = tab) }
    }

    fun toggleDiagnosticsExpanded() {
        _uiState.update { it.copy(showDiagnosticsExpanded = !it.showDiagnosticsExpanded) }
    }

    fun cycleTheme() {
        val next = when (_uiState.value.themePreference) {
            ThemePreference.LIGHT -> ThemePreference.DARK
            ThemePreference.DARK -> ThemePreference.SYSTEM
            ThemePreference.SYSTEM -> ThemePreference.LIGHT
        }
        viewModelScope.launch { settingsRepo.setTheme(next) }
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.25f, 4.0f)
        _uiState.update { it.copy(playbackSpeed = clamped) }
        viewModelScope.launch { settingsRepo.setPlaybackSpeed(clamped) }
    }

    fun adjustFontSize(delta: Int) {
        val next = (_uiState.value.editorFontSizeSp + delta).coerceIn(11, 20)
        viewModelScope.launch { settingsRepo.setEditorFontSize(next) }
    }

    /**
     * Skip to Start:
     * - If mid-trace (step > 0), jumps to the very first step (step 0).
     * - If already at step 0, exits trace mode back to IDLE so the editor is immediately editable.
     */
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

    /**
     * Skip to End:
     * - Compiles & traces if needed, then jumps straight to the final snapshot
     *   (stopping at an input prompt or error if encountered).
     */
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
                        executionStatus = status
                    )
                }
            }
            return
        }
        applyStepIndex(state.snapshots.lastIndex, playing = false)
    }

    fun resetExecution() {
        stopPlayback()
        resumePlayingAfterInput = false
        _uiState.update {
            it.copy(
                snapshots = emptyList(),
                currentStepIndex = -1,
                executionStatus = ExecutionStatus.IDLE,
                suppliedInputs = emptyList(),
                awaitingInputPrompt = null,
                traceCompleted = false,
                runtimeError = null
            )
        }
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
        val wasWaitingStep = state.currentStepIndex.coerceAtLeast(0)
        val shouldResumePlay = resumePlayingAfterInput
        resumePlayingAfterInput = false

        viewModelScope.launch {
            val trace = computeTrace(state.currentCode, state.language, updatedInputs)
            val nextStep = (wasWaitingStep).coerceAtMost(trace.snapshots.lastIndex.coerceAtLeast(0))
            _uiState.update { s ->
                val snap = trace.snapshots.getOrNull(nextStep)
                val newStatus = resolveStatusForSnapshot(snap, nextStep, trace.snapshots.lastIndex, trace.awaitingInputPrompt)
                s.copy(
                    suppliedInputs = updatedInputs,
                    snapshots = trace.snapshots,
                    currentStepIndex = nextStep,
                    awaitingInputPrompt = if (snap?.kind == StepKind.INPUT_WAIT) snap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = newStatus
                )
            }
            if (shouldResumePlay && _uiState.value.executionStatus != ExecutionStatus.AWAITING_INPUT) {
                startPlaybackLoop()
            }
        }
    }

    private fun buildTraceAndStart(autoPlay: Boolean) {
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
            _uiState.update {
                it.copy(
                    suppliedInputs = emptyList(),
                    snapshots = trace.snapshots,
                    currentStepIndex = firstIdx,
                    awaitingInputPrompt = if (firstSnap?.kind == StepKind.INPUT_WAIT) firstSnap.awaitingInputPrompt else null,
                    traceCompleted = trace.completed,
                    runtimeError = trace.errorMessage,
                    executionStatus = if (autoPlay && status == ExecutionStatus.PAUSED) ExecutionStatus.PLAYING else status
                )
            }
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
                awaitingInputPrompt = if (snap?.kind == StepKind.INPUT_WAIT) snap.awaitingInputPrompt else null
            )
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
        interpreter.executeTrace(code, language, inputs)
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
    }
}
