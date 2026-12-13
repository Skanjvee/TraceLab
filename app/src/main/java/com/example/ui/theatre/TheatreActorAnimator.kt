package com.example.ui.theatre

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ActorFlowState
import com.example.engine.TheaterQuadrant
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * Jeliot 3 Cross-Quadrant Animated Actor Flight Overlay.
 *
 * Physically animates value tokens with M3E spring physics (`ExpressiveMotionScheme.spatialSpec()`):
 * - Phase 1 (Gathering): Source value pills launch from Method / Constant / Instance cells into the
 *   Expression Evaluation Area (Top-Right).
 * - Phase 2 (Delivery): Evaluated result pill launches from the Expression Evaluation Area directly
 *   into the destination variable / array / object cell!
 */
@Composable
fun TheatreActorFlightOverlay(
    stepIndex: Int,
    actorFlow: ActorFlowState?,
    registry: TheatreNodeRegistry,
    playbackSpeed: Float,
    modifier: Modifier = Modifier
) {
    val motion = LocalExpressiveMotion.current
    if (actorFlow == null || motion.reducedMotion) return
    val syntaxColors = LocalSyntaxColors.current

    val gatherProgress = remember { Animatable(0f) }
    val deliverProgress = remember { Animatable(0f) }
    var activePhase by remember { mutableIntStateOf(0) } // 0 = idle, 1 = gathering, 2 = delivering

    LaunchedEffect(stepIndex, actorFlow) {
        gatherProgress.snapTo(0f)
        deliverProgress.snapTo(0f)

        val hasSources = actorFlow.sources.isNotEmpty()
        val hasDest = actorFlow.destination != null
        val holdMs = (140L / playbackSpeed.coerceAtLeast(0.4f)).toLong().coerceIn(50L, 260L)

        if (hasSources) {
            activePhase = 1
            gatherProgress.animateTo(
                targetValue = 1f,
                animationSpec = motion.spatialSpec()
            )
            delay(holdMs)
        }

        if (hasDest) {
            activePhase = 2
            deliverProgress.animateTo(
                targetValue = 1f,
                animationSpec = motion.spatialSpec()
            )
            delay(holdMs)
        }
        activePhase = 0
    }

    val evalCenter = registry.localRectOf("quad:eval:stage")?.center
        ?: registry.localRectOf(registry.quadrantKey(TheaterQuadrant.EXPRESSION_AREA))?.center
        ?: return

    val trailColor = syntaxColors.exprAccent.copy(alpha = 0.35f)
    val deliverTrailColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f)

    Box(modifier = modifier) {
        // Subtle dashed motion arc trails during active flight
        Canvas(modifier = Modifier.matchParentSize()) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
            if (activePhase == 1) {
                actorFlow.sources.forEachIndexed { idx, src ->
                    val start = registry.centerOfOrFallback(src.nodeId, src.quadrant) ?: return@forEachIndexed
                    val target = Offset(
                        evalCenter.x + (if (actorFlow.sources.size > 1) (if (idx == 0) -42f else 42f) else 0f),
                        evalCenter.y
                    )
                    val ctrl = Offset((start.x + target.x) * 0.5f, minOf(start.y, target.y) - 36f)
                    val path = Path().apply {
                        moveTo(start.x, start.y)
                        quadraticTo(ctrl.x, ctrl.y, target.x, target.y)
                    }
                    drawPath(path, trailColor, style = Stroke(width = 2.2f, cap = StrokeCap.Round, pathEffect = dash))
                }
            } else if (activePhase == 2 && actorFlow.destination != null) {
                val dest = registry.centerOfOrFallback(actorFlow.destination.nodeId, actorFlow.destination.quadrant)
                    ?: return@Canvas
                val ctrl = Offset((evalCenter.x + dest.x) * 0.5f, minOf(evalCenter.y, dest.y) - 28f)
                val path = Path().apply {
                    moveTo(evalCenter.x, evalCenter.y)
                    quadraticTo(ctrl.x, ctrl.y, dest.x, dest.y)
                }
                drawPath(path, deliverTrailColor, style = Stroke(width = 2.5f, cap = StrokeCap.Round, pathEffect = dash))
            }
        }

        // Phase 1: Flying Source Operand Value Chips -> Expression Evaluation Area
        if (activePhase == 1) {
            val t = gatherProgress.value.coerceIn(0f, 1.15f)
            val clampedT = t.coerceIn(0f, 1f)
            val fade = if (clampedT > 0.88f) ((1f - clampedT) / 0.12f).coerceIn(0f, 1f) else 1f

            actorFlow.sources.forEachIndexed { idx, src ->
                val start = registry.centerOfOrFallback(src.nodeId, src.quadrant) ?: return@forEachIndexed
                val target = Offset(
                    evalCenter.x + (if (actorFlow.sources.size > 1) (if (idx == 0) -42f else 42f) else 0f),
                    evalCenter.y
                )
                val ctrl = Offset((start.x + target.x) * 0.5f, minOf(start.y, target.y) - 36f)
                val pos = quadraticBezier(start, ctrl, target, clampedT)

                FlyingTokenPill(
                    text = src.valueText,
                    containerColor = syntaxColors.constActiveBg,
                    contentColor = syntaxColors.constActiveText,
                    position = pos,
                    scale = 0.92f + 0.14f * (1f - kotlin.math.abs(clampedT - 0.5f) * 2f),
                    alpha = fade
                )
            }
        }

        // Phase 2: Flying Result Value Chip -> Destination Variable / Heap Cell
        if (activePhase == 2 && actorFlow.destination != null) {
            val t = deliverProgress.value.coerceIn(0f, 1f)
            val dest = registry.centerOfOrFallback(actorFlow.destination.nodeId, actorFlow.destination.quadrant)
            if (dest != null) {
                val ctrl = Offset((evalCenter.x + dest.x) * 0.5f, minOf(evalCenter.y, dest.y) - 28f)
                val pos = quadraticBezier(evalCenter, ctrl, dest, t)
                val fade = if (t > 0.86f) ((1f - t) / 0.14f).coerceIn(0f, 1f) else 1f

                FlyingTokenPill(
                    text = actorFlow.resultText,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    position = pos,
                    scale = 1.0f + 0.12f * (1f - kotlin.math.abs(t - 0.5f) * 2f),
                    alpha = fade
                )
            }
        }
    }
}

@Composable
private fun FlyingTokenPill(
    text: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    position: Offset,
    scale: Float,
    alpha: Float
) {
    val label = if (text.length > 14) text.take(13) + "…" else text
    Box(
        modifier = Modifier
            .offset { IntOffset((position.x - 28f).roundToInt(), (position.y - 14f).roundToInt()) }
            .scale(scale)
            .alpha(alpha)
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp
            ),
            color = contentColor,
            maxLines = 1
        )
    }
}

private fun quadraticBezier(p0: Offset, p1: Offset, p2: Offset, t: Float): Offset {
    val u = 1f - t
    val x = u * u * p0.x + 2f * u * t * p1.x + t * t * p2.x
    val y = u * u * p0.y + 2f * u * t * p1.y + t * t * p2.y
    return Offset(x, y)
}
