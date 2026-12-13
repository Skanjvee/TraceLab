package com.example.ui.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.data.UserPreferences
import com.example.ui.theme.EditorFontFamily
import com.example.ui.theme.StaticThemeStyle
import com.example.ui.theme.ThemePreference
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun AppearanceSettingsContent(
    prefs: UserPreferences,
    actions: SettingsActions
) {
    val supportsDynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dynamicActive = prefs.dynamicColor && supportsDynamic
    val amoledActive = !dynamicActive && prefs.staticThemeStyle == StaticThemeStyle.AMOLED_BLACK

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SettingsGroupHeader("Theme & Palette")

        SettingsSegmentedOptionsRow(
            title = "Theme Mode",
            subtitle = if (amoledActive) {
                "Locked to pitch black while AMOLED Pitch Black theme is selected"
            } else {
                "Follow system appearance or lock dark/light mode"
            },
            options = listOf(
                ThemePreference.SYSTEM to "System",
                ThemePreference.DARK to "Dark",
                ThemePreference.LIGHT to "Light"
            ),
            selected = prefs.themePreference,
            onSelect = actions::setTheme,
            position = SegmentPosition.TOP,
            testTagPrefix = "setting_theme",
            enabled = !amoledActive
        )

        SettingsSwitchRow(
            title = "Dynamic Color",
            subtitle = if (supportsDynamic) {
                "Use wallpaper-based Material You colors across TraceLab"
            } else {
                "Requires Android 12 or higher — using static themes below"
            },
            checked = dynamicActive,
            onCheckedChange = actions::setDynamicColor,
            position = SegmentPosition.MIDDLE,
            testTag = "setting_dynamic_color",
            enabled = supportsDynamic
        )

        SettingsSegmentedOptionsRow(
            title = "Static Theme",
            subtitle = if (dynamicActive) {
                "Turn off Dynamic Color to use Light/VS Code Grey or AMOLED Pitch Black"
            } else {
                "Standard uses Light Grey–White / VS Code Dark Grey; AMOLED uses pitch black #000000"
            },
            options = listOf(
                StaticThemeStyle.STANDARD to "Standard",
                StaticThemeStyle.AMOLED_BLACK to "AMOLED Black"
            ),
            selected = prefs.staticThemeStyle,
            onSelect = actions::setStaticThemeStyle,
            position = SegmentPosition.BOTTOM,
            testTagPrefix = "setting_static_theme",
            enabled = !dynamicActive
        )
    }
}

@Composable
internal fun CodeEditorSettingsContent(
    prefs: UserPreferences,
    actions: SettingsActions
) {
    var fontDropdownExpanded by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // Group 1: Typography
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("Typography")

            // Font Size Stepper + Slider (synced live with Editor A- / A+)
            SettingsSegmentedCardItem(
                position = SegmentPosition.TOP,
                modifier = Modifier.testTag("setting_font_size")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Font Size",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Synced with the editor's A- / A+ controls",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = { actions.setEditorFontSize(prefs.editorFontSizeSp - 1) },
                                enabled = prefs.editorFontSizeSp > 11,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("setting_font_size_decrease")
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease font size", modifier = Modifier.size(18.dp))
                            }
                            Text(
                                text = "${prefs.editorFontSizeSp} sp",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FilledTonalIconButton(
                                onClick = { actions.setEditorFontSize(prefs.editorFontSizeSp + 1) },
                                enabled = prefs.editorFontSizeSp < 20,
                                modifier = Modifier
                                    .size(34.dp)
                                    .testTag("setting_font_size_increase")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase font size", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    Slider(
                        value = prefs.editorFontSizeSp.toFloat(),
                        onValueChange = { actions.setEditorFontSize(it.roundToInt()) },
                        valueRange = 11f..20f,
                        steps = 8,
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        ),
                        modifier = Modifier.testTag("setting_font_size_slider")
                    )
                }
            }

            // Font Family Picker with Live Monospace Preview
            SettingsSegmentedCardItem(
                position = SegmentPosition.BOTTOM,
                onClick = { fontDropdownExpanded = true },
                modifier = Modifier.testTag("setting_font_family")
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Font Family",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Monospace typeface for code and terminal",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = prefs.editorFontFamily.displayName,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ExpandMore,
                                        contentDescription = "Choose font family",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            DropdownMenu(
                                expanded = fontDropdownExpanded,
                                onDismissRequest = { fontDropdownExpanded = false }
                            ) {
                                EditorFontFamily.entries.forEach { family ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = family.displayName,
                                                fontFamily = family.toFontFamily(),
                                                fontWeight = if (family == prefs.editorFontFamily) FontWeight.Bold else FontWeight.Normal
                                            )
                                        },
                                        onClick = {
                                            fontDropdownExpanded = false
                                            actions.setEditorFontFamily(family)
                                        },
                                        modifier = Modifier.testTag("setting_font_${family.name.lowercase()}")
                                    )
                                }
                            }
                        }
                    }

                    // Crisp live preview strip
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "int sum = a + b; // 0x7FF0 -> 42",
                            fontFamily = prefs.editorFontFamily.toFontFamily(),
                            fontSize = prefs.editorFontSizeSp.coerceIn(11, 16).sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Group 2: Editing Behavior
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("Editing Behavior")

            SettingsSwitchRow(
                title = "Word Wrap",
                subtitle = "Wrap long lines inside the viewport instead of horizontal scrolling",
                checked = prefs.wordWrap,
                onCheckedChange = actions::setWordWrap,
                position = SegmentPosition.TOP,
                testTag = "setting_word_wrap"
            )

            SettingsSegmentedOptionsRow(
                title = "Indentation",
                subtitle = "Spaces inserted by TAB and auto-indent",
                options = listOf(2 to "2 Spaces", 4 to "4 Spaces"),
                selected = prefs.indentSpaces,
                onSelect = actions::setIndentSpaces,
                position = SegmentPosition.MIDDLE,
                testTagPrefix = "setting_indent"
            )

            SettingsSwitchRow(
                title = "Auto-Close Brackets & Quotes",
                subtitle = "Automatically pair (), [], {}, \"\", and '' while typing",
                checked = prefs.autoCloseBrackets,
                onCheckedChange = actions::setAutoCloseBrackets,
                position = SegmentPosition.BOTTOM,
                testTag = "setting_auto_close_brackets"
            )
        }
    }
}

@Composable
internal fun TheaterSettingsContent(
    prefs: UserPreferences,
    actions: SettingsActions
) {
    val speedPresets = listOf(0.5f to "0.5x", 1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x")
    val nearestSpeed = speedPresets.minByOrNull { abs(it.first - prefs.playbackSpeed) }?.first ?: 1.0f

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // Group 1: Playback & Motion
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("Playback & Motion")

            SettingsSegmentedOptionsRow(
                title = "Default Playback Speed",
                subtitle = "Synced with the bottom playback speed slider",
                options = speedPresets,
                selected = nearestSpeed,
                onSelect = actions::setPlaybackSpeed,
                position = SegmentPosition.TOP,
                testTagPrefix = "setting_speed"
            )

            SettingsSwitchRow(
                title = "Step Animations",
                subtitle = if (prefs.smoothAnimations) {
                    "Smooth spring transitions and animated value flights"
                } else {
                    "Instant updates with reduced motion"
                },
                checked = prefs.smoothAnimations,
                onCheckedChange = actions::setSmoothAnimations,
                position = SegmentPosition.BOTTOM,
                testTag = "setting_step_animations"
            )
        }

        // Group 2: Display & Safety
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("Display & Execution")

            SettingsSwitchRow(
                title = "Show Memory Addresses",
                subtitle = "Display hex addresses (e.g., 0x7FF0, 0x2000) on stack and heap cards",
                checked = prefs.showMemoryAddresses,
                onCheckedChange = actions::setShowMemoryAddresses,
                position = SegmentPosition.TOP,
                testTag = "setting_show_memory_addresses"
            )

            SettingsSwitchRow(
                title = "Step Narration",
                subtitle = "Show the live step explanation text in the bottom control bar",
                checked = prefs.showStepNarration,
                onCheckedChange = actions::setShowStepNarration,
                position = SegmentPosition.MIDDLE,
                testTag = "setting_step_narration"
            )

            SettingsSegmentedOptionsRow(
                title = "Execution Step Limit",
                subtitle = "Safely halt infinite loops after this many steps",
                options = listOf(500 to "500", 1000 to "1,000", 5000 to "5,000"),
                selected = prefs.executionStepLimit,
                onSelect = actions::setExecutionStepLimit,
                position = SegmentPosition.BOTTOM,
                testTagPrefix = "setting_step_limit"
            )
        }
    }
}

@Composable
internal fun TerminalSettingsContent(
    prefs: UserPreferences,
    actions: SettingsActions
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        SettingsGroupHeader("Terminal & Console")

        SettingsSwitchRow(
            title = "Clear Output on Run",
            subtitle = "Wipe previous stdout and stdin before starting each Terminal run",
            checked = prefs.clearOutputOnRun,
            onCheckedChange = actions::setClearOutputOnRun,
            position = SegmentPosition.TOP,
            testTag = "setting_clear_output_on_run"
        )

        SettingsSwitchRow(
            title = "Auto-Hide Left Console",
            subtitle = "Hide Console & I/O automatically while the Terminal tab is active",
            checked = prefs.autoHideLeftConsole,
            onCheckedChange = actions::setAutoHideLeftConsole,
            position = SegmentPosition.BOTTOM,
            testTag = "setting_auto_hide_left_console"
        )
    }
}

@Composable
internal fun GeneralSettingsContent(
    actions: SettingsActions
) {
    var showResetDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // Group 1: Reset
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("Preferences")

            SettingsSegmentedCardItem(
                position = SegmentPosition.SINGLE,
                containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.48f),
                onClick = { showResetDialog = true },
                modifier = Modifier.testTag("setting_reset_defaults")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.errorContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Reset Settings",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        Text(
                            text = "Restore all appearance, editor, theater, and terminal defaults",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.82f)
                        )
                    }
                }
            }
        }

        // Group 2: About TraceLab
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            SettingsGroupHeader("About TraceLab")

            SettingsSegmentedCardItem(
                position = SegmentPosition.TOP,
                modifier = Modifier.testTag("setting_about_version")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "TraceLab",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · Multi-language execution visualizer",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            SettingsSegmentedCardItem(
                position = SegmentPosition.BOTTOM,
                onClick = { showLicensesDialog = true },
                modifier = Modifier.testTag("setting_open_source_licenses")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Open-Source Licenses",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Jetpack Compose, Material 3, DataStore, and bundled typefaces",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }

    if (showResetDialog) {
        AlertDialog(
            onDismissRequest = { showResetDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Reset all settings?") },
            text = {
                Text(
                    text = "All appearance, code editor, theater, and terminal preferences will be restored to their default values. Your open code tabs will not be affected.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetDialog = false
                        actions.resetSettings()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_reset_settings_button")
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showResetDialog = false },
                    modifier = Modifier.testTag("cancel_reset_settings_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showLicensesDialog) {
        val licenses = remember {
            listOf(
                "Jetpack Compose & Material 3" to "Apache License 2.0",
                "AndroidX DataStore & Lifecycle" to "Apache License 2.0",
                "Kotlin Standard Library & Coroutines" to "Apache License 2.0",
                "JetBrains Mono Typeface" to "SIL Open Font License 1.1",
                "Fira Code Typeface" to "SIL Open Font License 1.1",
                "Roboto Mono Typeface" to "Apache License 2.0",
                "Space Grotesk & Plus Jakarta Sans" to "SIL Open Font License 1.1"
            )
        }
        AlertDialog(
            onDismissRequest = { showLicensesDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Description,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Open-Source Licenses") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    licenses.forEachIndexed { idx, (name, license) ->
                        if (idx > 0) {
                            HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                            )
                        }
                        Column {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = license,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showLicensesDialog = false },
                    modifier = Modifier.testTag("close_licenses_dialog_button")
                ) {
                    Text("Close")
                }
            }
        )
    }
}
