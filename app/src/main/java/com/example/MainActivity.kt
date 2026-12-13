package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.DebuggerViewModel
import com.example.ui.TraceLabApp
import com.example.ui.theme.TraceLabTheme

class MainActivity : ComponentActivity() {

    private val debuggerViewModel: DebuggerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingFileIntent(intent)
        }
        setContent {
            val uiState by debuggerViewModel.uiState.collectAsStateWithLifecycle()
            val prefs = uiState.preferences
            TraceLabTheme(
                themePreference = prefs.themePreference,
                dynamicColor = prefs.dynamicColor,
                staticThemeStyle = prefs.staticThemeStyle,
                smoothAnimations = prefs.smoothAnimations,
                editorFontFamily = prefs.editorFontFamily
            ) {
                TraceLabApp(viewModel = debuggerViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingFileIntent(intent)
    }

    override fun onStop() {
        debuggerViewModel.saveSessionNow()
        super.onStop()
    }

    private fun handleIncomingFileIntent(intent: Intent?) {
        if (intent == null) return
        val action = intent.action
        if (action == Intent.ACTION_VIEW || action == Intent.ACTION_EDIT) {
            intent.data?.let { uri ->
                debuggerViewModel.openFileFromUri(uri)
            }
        }
    }
}
