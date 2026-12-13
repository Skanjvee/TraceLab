package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FirstPage
import androidx.compose.material.icons.rounded.LastPage
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ExecutionStatus
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion

/**
 * Compact Jeliot 3 VCR Bottom Control Bar in Material 3 Expressive (M3E).
 *
 * Left:   Compact single-line Micro-step Explanation (Compile/Edit button removed)
 * Center: M3E Connected Button Group:
 *         [Skip to Start] [Previous Step] [Play / Pause] [Next Step] [Skip to End]
 * Right:  Continuous Animation Speed Slider + Step X / N counter
 */
@Composable
fun PlaybackDock(
    status: ExecutionStatus,
    currentStepIndex: Int,
    totalSteps: Int,
    activeLine: Int?,
    microStepExplanation: String?,
    showStepNarration: Boolean,
    playbackSpeed: Float,
    isCompactWidth: Boolean,
    onSkipToStart: () -> Unit,
    onStepBack: () -> Unit,
    onPlayPause: () -> Unit,
    onStepForward: () -> Unit,
    onSkipToEnd: () -> Unit,
    onSpeedChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val explanationText = when {
        !showStepNarration -> ""
        !microStepExplanation.isNullOrBlank() && activeLine != null -> "L$activeLine: $microStepExplanation"
        !microStepExplanation.isNullOrBlank() -> microStepExplanation
        else -> ""
    }

    val stepCounterText = if (totalSteps > 0 && currentStepIndex >= 0) {
        "${currentStepIndex + 1} / $totalSteps"
    } else {
        ""
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outlineVariant)

            if (isCompactWidth) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (explanationText.isNotEmpty() || stepCounterText.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = explanationText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp
                                ),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (stepCounterText.isNotEmpty()) {
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stepCounterText,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        VcrConnectedButtonGroup(
                            status = status,
                            canStepBack = currentStepIndex > 0,
                            hasTrace = totalSteps > 0,
                            onSkipToStart = onSkipToStart,
                            onStepBack = onStepBack,
                            onPlayPause = onPlayPause,
                            onStepForward = onStepForward,
                            onSkipToEnd = onSkipToEnd
                        )
                    }
                }
            } else {
                // Tablet Landscape Single-Row Docked Control Bar (60.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // LEFT: Micro-step explanation
                    Text(
                        text = explanationText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.5.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("micro_step_explanation")
                    )

                    // CENTER: M3E Connected Button Group
                    // [Skip to Start] [Previous Step] [Play / Pause] [Next Step] [Skip to End]
                    VcrConnectedButtonGroup(
                        status = status,
                        canStepBack = currentStepIndex > 0,
                        hasTrace = totalSteps > 0,
                        onSkipToStart = onSkipToStart,
                        onStepBack = onStepBack,
                        onPlayPause = onPlayPause,
                        onStepForward = onStepForward,
                        onSkipToEnd = onSkipToEnd
                    )

                    // RIGHT: Continuous Animation Speed Slider + Step Counter
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.widthIn(min = 210.dp, max = 265.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Speed,
                            contentDescription = "Animation speed",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Slider(
                            value = playbackSpeed,
                            onValueChange = onSpeedChange,
                            valueRange = 0.25f..4.0f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("playback_speed_slider")
                        )
                        Text(
                            text = stepCounterText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.testTag("step_counter_label")
                        )
                    }
                }
            }
        }
    }
}

/**
 * Material 3 Expressive Connected Button Group:
 * [Skip to Start] [Previous Step] [Play / Pause] [Next Step] [Skip to End]
 */
@Composable
private fun VcrConnectedButtonGroup(
    status: ExecutionStatus,
    canStepBack: Boolean,
    hasTrace: Boolean,
    onSkipToStart: () -> Unit,
    onStepBack: () -> Unit,
    onPlayPause: () -> Unit,
    onStepForward: () -> Unit,
    onSkipToEnd: () -> Unit
) {
    val motion = LocalExpressiveMotion.current
    val isPlaying = status == ExecutionStatus.PLAYING

    // M3E shape morphing: circular pill when paused -> expressive squircle when playing
    val playCorner by animateDpAsState(
        targetValue = if (isPlaying) 12.dp else 22.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "vcrPlayMorph"
    )
    val playBg by animateColorAsState(
        targetValue = if (isPlaying) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
        animationSpec = motion.effectsSpec(),
        label = "vcrPlayBg"
    )
    val playFg = if (isPlaying) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onPrimary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.testTag("vcr_connected_group")
    ) {
        // 1. Skip to Start
        ConnectedVcrSegment(
            icon = Icons.Rounded.FirstPage,
            contentDescription = "Skip to start",
            enabled = hasTrace,
            shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 6.dp, bottomEnd = 6.dp),
            onClick = onSkipToStart,
            modifier = Modifier.testTag("playback_skip_start_button")
        )

        // 2. Previous Step
        ConnectedVcrSegment(
            icon = Icons.Rounded.ChevronLeft,
            contentDescription = stringResource(R.string.action_step_back),
            enabled = canStepBack,
            shape = RoundedCornerShape(6.dp),
            onClick = onStepBack,
            modifier = Modifier.testTag("playback_step_back_button")
        )

        // 3. Play / Pause Center Primary Action
        Surface(
            onClick = onPlayPause,
            shape = RoundedCornerShape(playCorner),
            color = playBg,
            contentColor = playFg,
            modifier = Modifier
                .padding(horizontal = 2.dp)
                .height(42.dp)
                .width(56.dp)
                .testTag("playback_play_pause_button")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) stringResource(R.string.action_pause) else stringResource(R.string.action_play),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        // 4. Next Step
        ConnectedVcrSegment(
            icon = Icons.Rounded.ChevronRight,
            contentDescription = stringResource(R.string.action_step_forward),
            enabled = true,
            shape = RoundedCornerShape(6.dp),
            onClick = onStepForward,
            modifier = Modifier.testTag("playback_step_forward_button")
        )

        // 5. Skip to End
        ConnectedVcrSegment(
            icon = Icons.Rounded.LastPage,
            contentDescription = "Skip to end",
            enabled = true,
            shape = RoundedCornerShape(topStart = 6.dp, bottomStart = 6.dp, topEnd = 20.dp, bottomEnd = 20.dp),
            onClick = onSkipToEnd,
            modifier = Modifier.testTag("playback_skip_end_button")
        )
    }
}

@Composable
private fun ConnectedVcrSegment(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier
            .height(40.dp)
            .width(42.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f)
                },
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
