package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.R
import com.example.data.WorkspaceTab
import com.example.engine.CodeLanguage
import com.example.ui.theme.LocalCodeFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors
import kotlinx.coroutines.launch
import kotlin.math.abs

@Composable
fun WorkspaceTabStrip(
    tabs: List<WorkspaceTab>,
    activeTabId: String,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onRequestNewTab: () -> Unit,
    onRequestRenameTab: (WorkspaceTab) -> Unit,
    onRequestSaveTab: (WorkspaceTab) -> Unit,
    onDuplicateTab: (String) -> Unit,
    onMoveTab: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val motion = LocalExpressiveMotion.current
    val codeFont = LocalCodeFontFamily.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val coroutineScope = rememberCoroutineScope()

    var menuTabId by remember { mutableStateOf<String?>(null) }
    var heldTabId by remember { mutableStateOf<String?>(null) }
    var draggingTabId by remember { mutableStateOf<String?>(null) }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }

    val latestTabs by rememberUpdatedState(tabs)
    val latestOnSelectTab by rememberUpdatedState(onSelectTab)
    val latestOnMoveTab by rememberUpdatedState(onMoveTab)

    val activeIdx = tabs.indexOfFirst { it.id == activeTabId }
    LaunchedEffect(activeTabId, tabs.size) {
        if (activeIdx < 0 || draggingTabId != null) return@LaunchedEffect
        val layoutInfo = listState.layoutInfo
        val visibleItem = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeTabId }
        if (visibleItem == null) {
            listState.animateScrollToItem(activeIdx)
        } else {
            val itemStart = visibleItem.offset
            val itemEnd = visibleItem.offset + visibleItem.size
            val viewportStart = layoutInfo.viewportStartOffset
            val viewportEnd = layoutInfo.viewportEndOffset
            when {
                itemStart < viewportStart -> listState.animateScrollBy((itemStart - viewportStart - 12).toFloat())
                itemEnd > viewportEnd -> listState.animateScrollBy((itemEnd - viewportEnd + 12).toFloat())
            }
        }
    }

    val tabColorSpec = remember(motion.reducedMotion) {
        if (motion.reducedMotion) {
            snap<Color>()
        } else {
            tween<Color>(durationMillis = 160, easing = FastOutSlowInEasing)
        }
    }

    LazyRow(
        state = listState,
        modifier = modifier.testTag("workspace_tab_strip"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        contentPadding = PaddingValues(horizontal = 2.dp)
    ) {
        items(tabs, key = { it.id }) { tab ->
            val selected = tab.id == activeTabId
            val isHeld = heldTabId == tab.id
            val isDragging = draggingTabId == tab.id

            val dotColor = when (tab.language) {
                CodeLanguage.CPP -> syntaxColors.cppBadge
                CodeLanguage.JAVA -> syntaxColors.javaBadge
                CodeLanguage.PYTHON -> syntaxColors.pythonBadge
            }
            val bg by animateColorAsState(
                targetValue = when {
                    isDragging || isHeld -> MaterialTheme.colorScheme.secondaryContainer
                    selected -> MaterialTheme.colorScheme.primaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                },
                animationSpec = tabColorSpec,
                label = "tabBg_${tab.id}"
            )
            val fg by animateColorAsState(
                targetValue = when {
                    isDragging || isHeld -> MaterialTheme.colorScheme.onSecondaryContainer
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                animationSpec = tabColorSpec,
                label = "tabFg_${tab.id}"
            )
            val scale by animateFloatAsState(
                targetValue = if (isDragging || isHeld) 1.05f else 1f,
                animationSpec = motion.fastSpatialSpec(),
                label = "tabScale_${tab.id}"
            )

            var itemCoords by remember(tab.id) { mutableStateOf<LayoutCoordinates?>(null) }

            Box(
                modifier = Modifier
                    .then(if (!isDragging) Modifier.animateItem() else Modifier)
                    .zIndex(if (isDragging || isHeld) 10f else 0f)
                    .onGloballyPositioned { itemCoords = it }
                    .pointerInput(tab.id) {
                        val dragSlopPx = 10.dp.toPx()
                        val edgeScrollZonePx = 36.dp.toPx()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val longPressTimeout = viewConfiguration.longPressTimeoutMillis
                            val touchSlop = viewConfiguration.touchSlop

                            var pointerUp = false
                            var tapConsumed = false
                            var movedBeforeLongPress = false

                            withTimeoutOrNull(longPressTimeout) {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) {
                                        pointerUp = true
                                        tapConsumed = change?.isConsumed ?: true
                                        return@withTimeoutOrNull
                                    }
                                    if ((change.position - down.position).getDistance() > touchSlop) {
                                        movedBeforeLongPress = true
                                        return@withTimeoutOrNull
                                    }
                                }
                            }

                            if (movedBeforeLongPress) return@awaitEachGesture

                            if (pointerUp) {
                                if (!tapConsumed) {
                                    menuTabId = null
                                    latestOnSelectTab(tab.id)
                                }
                                return@awaitEachGesture
                            }

                            // Long-press triggered!
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            heldTabId = tab.id
                            menuTabId = null
                            dragOffsetX = 0f

                            var lastRootX = itemCoords?.localToRoot(down.position)?.x ?: down.position.x
                            var totalMovedX = 0f
                            var enteredDrag = false

                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                    if (change == null || !change.pressed) break

                                    val currentRootX = itemCoords?.localToRoot(change.position)?.x ?: change.position.x
                                    val dx = currentRootX - lastRootX
                                    lastRootX = currentRootX

                                    if (dx != 0f) {
                                        totalMovedX += dx
                                        if (!enteredDrag && abs(totalMovedX) > dragSlopPx) {
                                            enteredDrag = true
                                            draggingTabId = tab.id
                                            dragOffsetX = totalMovedX
                                        } else if (enteredDrag) {
                                            dragOffsetX += dx
                                        }
                                        change.consume()

                                        if (enteredDrag) {
                                            val layoutInfo = listState.layoutInfo
                                            val visibleItems = layoutInfo.visibleItemsInfo
                                            val draggedInfo = visibleItems.firstOrNull { it.key == tab.id }
                                            if (draggedInfo != null) {
                                                val currentIndex = latestTabs.indexOfFirst { it.id == tab.id }
                                                val draggedLeft = draggedInfo.offset + dragOffsetX
                                                val draggedRight = draggedLeft + draggedInfo.size
                                                val draggedCenter = draggedLeft + draggedInfo.size / 2f

                                                // Swap with right neighbor
                                                if (currentIndex in 0 until latestTabs.lastIndex) {
                                                    val nextTab = latestTabs[currentIndex + 1]
                                                    val nextInfo = visibleItems.firstOrNull { it.key == nextTab.id }
                                                    if (nextInfo != null) {
                                                        val nextMid = nextInfo.offset + nextInfo.size / 2f
                                                        if (draggedCenter > nextMid) {
                                                            val shift = (nextInfo.offset + nextInfo.size) -
                                                                (draggedInfo.offset + draggedInfo.size)
                                                            latestOnMoveTab(currentIndex, currentIndex + 1)
                                                            dragOffsetX -= shift.toFloat()
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }

                                                // Swap with left neighbor
                                                if (currentIndex > 0) {
                                                    val prevTab = latestTabs[currentIndex - 1]
                                                    val prevInfo = visibleItems.firstOrNull { it.key == prevTab.id }
                                                    if (prevInfo != null) {
                                                        val prevMid = prevInfo.offset + prevInfo.size / 2f
                                                        if (draggedCenter < prevMid) {
                                                            val shift = draggedInfo.offset - prevInfo.offset
                                                            latestOnMoveTab(currentIndex, currentIndex - 1)
                                                            dragOffsetX += shift.toFloat()
                                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                }

                                                // Gentle edge auto-scroll when dragging near left/right edge of tab strip
                                                if (draggedRight > layoutInfo.viewportEndOffset - edgeScrollZonePx && dx > 0f) {
                                                    coroutineScope.launch { listState.scrollBy(dx.coerceAtMost(24f)) }
                                                } else if (draggedLeft < layoutInfo.viewportStartOffset + edgeScrollZonePx && dx < 0f) {
                                                    coroutineScope.launch { listState.scrollBy(dx.coerceAtLeast(-24f)) }
                                                }
                                            }
                                        }
                                    }
                                }
                            } finally {
                                heldTabId = null
                                draggingTabId = null
                                dragOffsetX = 0f
                            }

                            // Pure press-and-hold without dragging -> open tab context dropdown
                            if (!enteredDrag) {
                                menuTabId = tab.id
                            }
                        }
                    }
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = bg,
                    shadowElevation = if (isDragging || isHeld) 6.dp else 0.dp,
                    modifier = Modifier
                        .height(32.dp)
                        .graphicsLayer {
                            translationX = if (isDragging) dragOffsetX else 0f
                            scaleX = scale
                            scaleY = scale
                        }
                        .then(
                            if (isDragging || isHeld) {
                                Modifier.border(
                                    width = 1.dp,
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                            } else {
                                Modifier
                            }
                        )
                        .testTag("workspace_tab_${tab.id}")
                ) {
                    Row(
                        modifier = Modifier.padding(
                            start = 10.dp,
                            end = if (tabs.size > 1) 5.dp else 10.dp
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = if (tab.hasUnsavedFileChanges) "${tab.title} •" else tab.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = codeFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.5.sp
                            ),
                            color = fg,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (tabs.size > 1) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        menuTabId = null
                                        onCloseTab(tab.id)
                                    }
                                    .testTag("close_tab_${tab.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close ${tab.title}",
                                    tint = fg.copy(alpha = 0.78f),
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }

                DropdownMenu(
                    expanded = menuTabId == tab.id,
                    onDismissRequest = { menuTabId = null },
                    modifier = Modifier.testTag("tab_context_menu_${tab.id}")
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tab_action_rename)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.DriveFileRenameOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuTabId = null
                            onRequestRenameTab(tab)
                        },
                        modifier = Modifier.testTag("tab_menu_rename")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tab_action_save_device)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Save,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuTabId = null
                            onRequestSaveTab(tab)
                        },
                        modifier = Modifier.testTag("tab_menu_save")
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.tab_action_duplicate)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        onClick = {
                            menuTabId = null
                            onDuplicateTab(tab.id)
                        },
                        modifier = Modifier.testTag("tab_menu_duplicate")
                    )
                }
            }
        }

        item(key = "new_tab_action") {
            Surface(
                onClick = onRequestNewTab,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .size(30.dp)
                    .testTag("new_tab_button")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = stringResource(R.string.action_new_tab),
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun RenameTabDialog(
    initialTitle: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var text by remember(initialTitle) { mutableStateOf(initialTitle) }
    val trimmed = text.trim()

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DriveFileRenameOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.dialog_rename_tab_title),
                style = MaterialTheme.typography.titleMedium
            )
        },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.dialog_rename_tab_label)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (trimmed.isNotEmpty()) onConfirm(trimmed)
                    }
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_tab_input")
            )
        },
        confirmButton = {
            Button(
                onClick = { if (trimmed.isNotEmpty()) onConfirm(trimmed) },
                enabled = trimmed.isNotEmpty(),
                modifier = Modifier.testTag("confirm_rename_tab_button")
            ) {
                Text(stringResource(R.string.tab_action_rename))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel_rename_tab_button")
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
