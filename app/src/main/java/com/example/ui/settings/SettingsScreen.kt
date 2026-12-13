package com.example.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.UserPreferences
import com.example.ui.theme.EditorFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.StaticThemeStyle
import com.example.ui.theme.ThemePreference

enum class SettingsCategory(
    val title: String,
    val subtitle: String,
    val icon: ImageVector
) {
    APPEARANCE("Appearance", "Theme, dynamic color, AMOLED", Icons.Rounded.Palette),
    CODE_EDITOR("Code Editor", "Font, wrap, indentation", Icons.Rounded.Code),
    THEATER("Theater & Visualizer", "Speed, motion, memory", Icons.Rounded.Timeline),
    TERMINAL("Terminal & I/O", "Output, console layout", Icons.Rounded.Terminal),
    GENERAL("General", "Reset, version, licenses", Icons.Rounded.Tune)
}

interface SettingsActions {
    fun setTheme(theme: ThemePreference)
    fun setDynamicColor(enabled: Boolean)
    fun setStaticThemeStyle(style: StaticThemeStyle)
    fun setEditorFontSize(sizeSp: Int)
    fun setEditorFontFamily(family: EditorFontFamily)
    fun setWordWrap(enabled: Boolean)
    fun setIndentSpaces(spaces: Int)
    fun setAutoCloseBrackets(enabled: Boolean)
    fun setPlaybackSpeed(speed: Float)
    fun setSmoothAnimations(enabled: Boolean)
    fun setShowMemoryAddresses(enabled: Boolean)
    fun setShowStepNarration(enabled: Boolean)
    fun setExecutionStepLimit(limit: Int)
    fun setClearOutputOnRun(enabled: Boolean)
    fun setAutoHideLeftConsole(enabled: Boolean)
    fun resetSettings()
}

/**
 * TraceLab M3E Settings Screen:
 * - Tablet Landscape (>= 600.dp): Two-pane master–detail layout with tonal surface separation
 *   (`surfaceContainerLow` left category rail ~280dp vs. `surface` right detail pane).
 * - Compact / Portrait (< 600.dp): Single-pane list-to-detail navigation flow.
 */
@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    actions: SettingsActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.APPEARANCE) }
    var compactShowingDetail by rememberSaveable { mutableStateOf(false) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .testTag("settings_screen")
    ) {
        val isTwoPane = maxWidth >= 600.dp

        BackHandler {
            if (!isTwoPane && compactShowingDetail) {
                compactShowingDetail = false
            } else {
                onClose()
            }
        }

        if (isTwoPane) {
            Row(modifier = Modifier.fillMaxSize()) {
                // LEFT PANE: Navigation Rail / Category List (280.dp fixed width, tonal surfaceContainerLow)
                SettingsCategoryRail(
                    selectedCategory = selectedCategory,
                    onSelectCategory = { selectedCategory = it },
                    onBack = onClose,
                    modifier = Modifier
                        .width(284.dp)
                        .fillMaxHeight()
                )

                // RIGHT PANE: Detail Content (fills remaining width on `surface`, subtle tonal step, no harsh divider)
                SettingsDetailPane(
                    category = selectedCategory,
                    prefs = prefs,
                    actions = actions,
                    showBackButton = false,
                    onBack = onClose,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                )
            }
        } else {
            val motion = LocalExpressiveMotion.current
            AnimatedContent(
                targetState = compactShowingDetail,
                transitionSpec = {
                    if (targetState) {
                        (slideInHorizontally(motion.fastSpatialSpec()) { it / 4 } + fadeIn(motion.effectsSpec())) togetherWith
                            (slideOutHorizontally(motion.fastSpatialSpec()) { -it / 6 } + fadeOut(motion.effectsSpec()))
                    } else {
                        (slideInHorizontally(motion.fastSpatialSpec()) { -it / 4 } + fadeIn(motion.effectsSpec())) togetherWith
                            (slideOutHorizontally(motion.fastSpatialSpec()) { it / 6 } + fadeOut(motion.effectsSpec()))
                    }
                },
                label = "compactSettingsNav"
            ) { showingDetail ->
                if (!showingDetail) {
                    SettingsCategoryRail(
                        selectedCategory = null,
                        onSelectCategory = { cat ->
                            selectedCategory = cat
                            compactShowingDetail = true
                        },
                        onBack = onClose,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    SettingsDetailPane(
                        category = selectedCategory,
                        prefs = prefs,
                        actions = actions,
                        showBackButton = true,
                        onBack = { compactShowingDetail = false },
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCategoryRail(
    selectedCategory: SettingsCategory?,
    onSelectCategory: (SettingsCategory) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        // Header: Back / Close Button + Settings Title
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Close settings",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SettingsCategory.entries.forEach { category ->
                val isSelected = selectedCategory == category
                CategoryRailRow(
                    category = category,
                    selected = isSelected,
                    onClick = { onSelectCategory(category) }
                )
            }
        }
    }
}

@Composable
private fun CategoryRailRow(
    category: SettingsCategory,
    selected: Boolean,
    onClick: () -> Unit
) {
    val motion = LocalExpressiveMotion.current
    val bg by animateColorAsState(
        targetValue = if (selected) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            Color.Transparent
        },
        animationSpec = motion.effectsSpec(),
        label = "catPillBg_${category.name}"
    )
    val contentColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val subtitleColor = if (selected) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = bg,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_category_${category.name.lowercase()}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = category.icon,
                contentDescription = null,
                tint = if (selected) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 14.sp
                    ),
                    color = contentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = category.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsDetailPane(
    category: SettingsCategory,
    prefs: UserPreferences,
    actions: SettingsActions,
    showBackButton: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = LocalExpressiveMotion.current
    val scroll = rememberScrollState()

    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
            .navigationBarsPadding()
    ) {
        AnimatedContent(
            targetState = category,
            transitionSpec = {
                (fadeIn(motion.effectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 16 }) togetherWith
                    (fadeOut(motion.effectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 24 })
            },
            label = "settingsCategoryDetail"
        ) { activeCategory ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scroll)
                    .padding(horizontal = if (showBackButton) 16.dp else 32.dp, vertical = 20.dp)
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 680.dp)
                ) {
                    // Category Detail Header
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(bottom = 22.dp)
                    ) {
                        if (showBackButton) {
                            IconButton(
                                onClick = onBack,
                                modifier = Modifier
                                    .size(42.dp)
                                    .testTag("settings_detail_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Back to categories",
                                    tint = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Text(
                            text = activeCategory.title,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    when (activeCategory) {
                        SettingsCategory.APPEARANCE -> AppearanceSettingsContent(prefs, actions)
                        SettingsCategory.CODE_EDITOR -> CodeEditorSettingsContent(prefs, actions)
                        SettingsCategory.THEATER -> TheaterSettingsContent(prefs, actions)
                        SettingsCategory.TERMINAL -> TerminalSettingsContent(prefs, actions)
                        SettingsCategory.GENERAL -> GeneralSettingsContent(actions)
                    }

                    Spacer(Modifier.height(32.dp))
                }
            }
        }
    }
}

// ==================== M3E SEGMENTED LIST CARD PRIMITIVES ====================

enum class SegmentPosition { SINGLE, TOP, MIDDLE, BOTTOM }

fun segmentedCardShape(position: SegmentPosition): Shape = when (position) {
    SegmentPosition.SINGLE -> RoundedCornerShape(22.dp)
    SegmentPosition.TOP -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
    SegmentPosition.MIDDLE -> RoundedCornerShape(5.dp)
    SegmentPosition.BOTTOM -> RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
}

@Composable
fun SettingsGroupHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.9.sp),
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 8.dp, bottom = 8.dp)
    )
}

@Composable
fun SettingsSegmentedCardItem(
    position: SegmentPosition,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val shape = segmentedCardShape(position)
    Surface(
        shape = shape,
        color = containerColor,
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp)
        ) {
            content()
        }
    }
}

@Composable
fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    position: SegmentPosition,
    testTag: String,
    enabled: Boolean = true
) {
    SettingsSegmentedCardItem(
        position = position,
        onClick = if (enabled) ({ onCheckedChange(!checked) }) else null,
        modifier = Modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                )
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                enabled = enabled,
                thumbContent = if (checked) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            modifier = Modifier.size(SwitchDefaults.IconSize)
                        )
                    }
                } else null
            )
        }
    }
}

@Composable
fun <T> SettingsSegmentedOptionsRow(
    title: String,
    subtitle: String,
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    position: SegmentPosition,
    testTagPrefix: String,
    enabled: Boolean = true
) {
    val motion = LocalExpressiveMotion.current
    SettingsSegmentedCardItem(position = position) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(50))
                    .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(
                            alpha = if (enabled) 1f else 0.5f
                        )
                    )
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                options.forEach { (value, label) ->
                    val isSelected = value == selected
                    val bg by animateColorAsState(
                        targetValue = when {
                            isSelected && enabled -> MaterialTheme.colorScheme.secondaryContainer
                            isSelected && !enabled -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                            else -> Color.Transparent
                        },
                        animationSpec = motion.effectsSpec(),
                        label = "segOpt_$label"
                    )
                    val fg = when {
                        isSelected && enabled -> MaterialTheme.colorScheme.onSecondaryContainer
                        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }

                    Surface(
                        onClick = { if (enabled) onSelect(value) },
                        enabled = enabled,
                        shape = RoundedCornerShape(50),
                        color = bg,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .testTag("${testTagPrefix}_${label.lowercase().replace(" ", "_")}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = fg,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                            }
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 12.5.sp
                                ),
                                color = fg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
