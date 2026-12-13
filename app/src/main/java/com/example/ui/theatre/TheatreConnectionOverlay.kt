package com.example.ui.theatre

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.example.engine.LinkKind
import com.example.engine.MemoryLink
import com.example.engine.TheaterQuadrant
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

@Stable
class TheatreNodeRegistry {
    var stageRootBounds: Rect = Rect.Zero
    val nodeBounds = mutableStateMapOf<String, Rect>()

    fun updateStageRoot(coords: LayoutCoordinates) {
        if (coords.isAttached) {
            stageRootBounds = coords.boundsInRoot()
        }
    }

    fun registerNode(nodeId: String, coords: LayoutCoordinates) {
        if (coords.isAttached) {
            nodeBounds[nodeId] = coords.boundsInRoot()
        }
    }

    fun localRectOf(nodeId: String): Rect? {
        val root = nodeBounds[nodeId] ?: return null
        if (stageRootBounds == Rect.Zero) return null
        return root.translate(-stageRootBounds.left, -stageRootBounds.top)
    }

    fun quadrantKey(quadrant: TheaterQuadrant): String = when (quadrant) {
        TheaterQuadrant.METHOD_AREA -> "quad:method"
        TheaterQuadrant.EXPRESSION_AREA -> "quad:eval"
        TheaterQuadrant.CONSTANT_AREA -> "quad:const"
        TheaterQuadrant.INSTANCE_AREA -> "quad:instance"
    }

    fun centerOfOrFallback(nodeId: String, fallbackQuadrant: TheaterQuadrant): Offset? {
        localRectOf(nodeId)?.let { return it.center }
        localRectOf(quadrantKey(fallbackQuadrant))?.let { return it.center }
        return null
    }
}

fun Modifier.registerTheatreNode(
    registry: TheatreNodeRegistry,
    nodeId: String
): Modifier = this.onGloballyPositioned { coords ->
    registry.registerNode(nodeId, coords)
}

/**
 * Draws live smooth cubic Bezier pointer and reference arrows on a Canvas overlay
 * across the 4-quadrant Jeliot 3 Theater:
 * - Method Area (Top-Left) -> Instance & Array Area (Bottom-Right) diagonal smooth S-curves
 * - Method Area -> Method Area intra-stack arcs for C++ pointers (`int* p = &x`) & references (`int& a`)
 * - Constant & Static Area -> Instance Area horizontal Bezier curves
 */
@Composable
fun TheatreConnectionOverlay(
    registry: TheatreNodeRegistry,
    links: List<MemoryLink>,
    cppPointerColor: Color,
    cppRefColor: Color,
    pythonBindingColor: Color,
    javaRefColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(9f, 6f), 0f)
        val stageW = size.width
        val stageH = size.height

        links.forEachIndexed { idx, link ->
            val from = registry.localRectOf(link.fromNodeId) ?: return@forEachIndexed
            val to = registry.localRectOf(link.toNodeId) ?: return@forEachIndexed

            // Skip clipped/off-screen anchors outside the theater canvas bounds
            if (from.bottom < 0f || from.top > stageH || to.bottom < 0f || to.top > stageH) {
                return@forEachIndexed
            }

            val baseColor = when (link.kind) {
                LinkKind.CPP_POINTER -> cppPointerColor
                LinkKind.CPP_REFERENCE -> cppRefColor
                LinkKind.PYTHON_BINDING -> pythonBindingColor
                LinkKind.JAVA_REFERENCE -> javaRefColor
            }
            val color = if (link.isHighlighted) baseColor else baseColor.copy(alpha = 0.62f)
            val strokeWidth = if (link.isHighlighted) 3.8f else 2.2f

            val sameColumn = abs(from.center.x - to.center.x) < 110f
            val start: Offset
            val end: Offset
            val c1: Offset
            val c2: Offset

            if (sameColumn) {
                // Intra-Method-Area C++ pointer/reference arrow (e.g. int* ptr = &x or int& a -> x)
                start = Offset((from.right - 2f).coerceAtMost(stageW - 8f), from.center.y)
                end = Offset((to.right + 3f).coerceAtMost(stageW - 6f), to.center.y)
                val bulge = (32f + (idx % 3) * 14f).coerceAtMost((stageW - maxOf(start.x, end.x) - 10f).coerceAtLeast(24f))
                val maxX = maxOf(start.x, end.x) + bulge
                c1 = Offset(maxX, start.y)
                c2 = Offset(maxX, end.y)
            } else {
                // Cross-quadrant arrow: Method Area (Top-Left) -> Instance Area (Bottom-Right)
                val leftToRight = to.center.x >= from.center.x
                start = if (leftToRight) Offset(from.right, from.center.y) else Offset(from.left, from.center.y)
                end = if (leftToRight) Offset(to.left - 3f, to.center.y) else Offset(to.right + 3f, to.center.y)

                val dx = end.x - start.x
                val dy = end.y - start.y
                val curveOffset = (idx % 3 - 1) * 10f
                c1 = Offset(start.x + dx * 0.52f, start.y + dy * 0.14f + curveOffset)
                c2 = Offset(end.x - dx * 0.42f, end.y - dy * 0.10f + curveOffset)
            }

            // Origin anchor dot
            drawCircle(
                color = color,
                radius = if (link.isHighlighted) 4.8f else 3.6f,
                center = start
            )

            // Cubic Bezier Curve
            val path = Path().apply {
                moveTo(start.x, start.y)
                cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y)
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(
                    width = strokeWidth,
                    cap = StrokeCap.Round,
                    pathEffect = if (link.kind == LinkKind.CPP_REFERENCE) dashEffect else null
                )
            )

            // Crisp directional arrowhead tangent to c2 -> end
            val angle = atan2((end.y - c2.y).toDouble(), (end.x - c2.x).toDouble())
            val headLen = if (link.isHighlighted) 13.5f else 10.5f
            val spread = 0.46
            val arrow1 = Offset(
                (end.x - headLen * cos(angle - spread)).toFloat(),
                (end.y - headLen * sin(angle - spread)).toFloat()
            )
            val arrow2 = Offset(
                (end.x - headLen * cos(angle + spread)).toFloat(),
                (end.y - headLen * sin(angle + spread)).toFloat()
            )
            val headPath = Path().apply {
                moveTo(end.x, end.y)
                lineTo(arrow1.x, arrow1.y)
                lineTo(arrow2.x, arrow2.y)
                close()
            }
            drawPath(path = headPath, color = color)
        }
    }
}
