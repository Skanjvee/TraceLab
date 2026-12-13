package com.example.data

import android.content.Context
import com.example.engine.CodeLanguage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class WorkspaceTab(
    val id: String,
    val title: String,
    val language: CodeLanguage,
    val code: String,
    val breakpoints: Set<Int> = emptySet(),
    val fileUri: String? = null,
    val hasUnsavedFileChanges: Boolean = false
)

data class SavedWorkspaceSession(
    val tabs: List<WorkspaceTab>,
    val activeTabId: String,
    val theaterViewMode: String = "THEATER",
    val activePhoneTab: String = "CODE",
    val currentStepIndex: Int = -1,
    val suppliedInputs: List<String> = emptyList(),
    val wasTracing: Boolean = false
)

/**
 * Local JSON-backed workspace session repository so closing and reopening the app
 * restores every open tab, unsaved code, linked file URI, breakpoints, active tab,
 * view mode, and step-by-step execution position seamlessly.
 */
class WorkspaceRepository(context: Context) {

    private val sessionFile = File(context.filesDir, "tracelab_workspace_session.json")
    private val tempFile = File(context.filesDir, "tracelab_workspace_session.tmp")

    suspend fun loadSession(): SavedWorkspaceSession? = withContext(Dispatchers.IO) {
        loadSessionSync()
    }

    fun loadSessionSync(): SavedWorkspaceSession? {
        if (!sessionFile.exists()) return null
        return runCatching {
            val raw = sessionFile.readText(Charsets.UTF_8)
            if (raw.isBlank()) return null
            val root = JSONObject(raw)
            val tabsArr = root.optJSONArray("tabs") ?: return null
            val tabs = mutableListOf<WorkspaceTab>()
            for (i in 0 until tabsArr.length()) {
                val obj = tabsArr.optJSONObject(i) ?: continue
                val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = obj.optString("title").takeIf { it.isNotBlank() } ?: "main.cpp"
                val langName = obj.optString("language", CodeLanguage.CPP.name)
                val language = runCatching { CodeLanguage.valueOf(langName) }.getOrDefault(CodeLanguage.CPP)
                val code = obj.optString("code", "")
                val bpArr = obj.optJSONArray("breakpoints")
                val breakpoints = mutableSetOf<Int>()
                if (bpArr != null) {
                    for (j in 0 until bpArr.length()) {
                        breakpoints.add(bpArr.optInt(j))
                    }
                }
                val fileUri = obj.optString("fileUri", "").takeIf { it.isNotBlank() }
                val hasUnsaved = obj.optBoolean("hasUnsavedFileChanges", false)
                tabs.add(
                    WorkspaceTab(
                        id = id,
                        title = title,
                        language = language,
                        code = code,
                        breakpoints = breakpoints,
                        fileUri = fileUri,
                        hasUnsavedFileChanges = hasUnsaved
                    )
                )
            }
            if (tabs.isEmpty()) return null

            val activeTabId = root.optString("activeTabId", tabs.first().id)
                .takeIf { candidate -> tabs.any { it.id == candidate } }
                ?: tabs.first().id

            val inputsArr = root.optJSONArray("suppliedInputs")
            val inputs = mutableListOf<String>()
            if (inputsArr != null) {
                for (i in 0 until inputsArr.length()) {
                    inputs.add(inputsArr.optString(i, ""))
                }
            }

            SavedWorkspaceSession(
                tabs = tabs,
                activeTabId = activeTabId,
                theaterViewMode = root.optString("theaterViewMode", "THEATER"),
                activePhoneTab = root.optString("activePhoneTab", "CODE"),
                currentStepIndex = root.optInt("currentStepIndex", -1),
                suppliedInputs = inputs,
                wasTracing = root.optBoolean("wasTracing", false)
            )
        }.getOrNull()
    }

    suspend fun saveSession(session: SavedWorkspaceSession) = withContext(Dispatchers.IO) {
        saveSessionSync(session)
    }

    fun saveSessionSync(session: SavedWorkspaceSession) {
        runCatching {
            val root = JSONObject().apply {
                put("version", 1)
                put("activeTabId", session.activeTabId)
                put("theaterViewMode", session.theaterViewMode)
                put("activePhoneTab", session.activePhoneTab)
                put("currentStepIndex", session.currentStepIndex)
                put("wasTracing", session.wasTracing)
                put("suppliedInputs", JSONArray().apply {
                    session.suppliedInputs.forEach { put(it) }
                })
                put("tabs", JSONArray().apply {
                    session.tabs.forEach { tab ->
                        put(JSONObject().apply {
                            put("id", tab.id)
                            put("title", tab.title)
                            put("language", tab.language.name)
                            put("code", tab.code)
                            put("breakpoints", JSONArray().apply {
                                tab.breakpoints.sorted().forEach { put(it) }
                            })
                            if (tab.fileUri != null) put("fileUri", tab.fileUri)
                            put("hasUnsavedFileChanges", tab.hasUnsavedFileChanges)
                        })
                    }
                })
            }
            tempFile.writeText(root.toString(), Charsets.UTF_8)
            if (tempFile.renameTo(sessionFile).not()) {
                sessionFile.writeText(root.toString(), Charsets.UTF_8)
                tempFile.delete()
            }
        }
    }
}
