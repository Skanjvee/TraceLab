package com.example.ui.theatre

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.CallTreeNode
import com.example.ui.theme.JetBrainsMonoFontFamily

/**
 * Live Jeliot 3 Call Tree View showing the full method invocation hierarchy,
 * arguments, return values, recursion nesting, and currently active call.
 */
@Composable
fun CallTreeView(
    nodes: List<CallTreeNode>,
    modifier: Modifier = Modifier
) {
    if (nodes.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("call_tree_empty"),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Rounded.AccountTree,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(32.dp)
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Step or play to build the live Call Tree",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()
    val nodeRects = remember { mutableStateMapOf<Int, Rect>() }
    var rootBounds = remember { Rect.Zero }

    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val activeLineColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(vScroll)
            .horizontalScroll(hScroll)
            .onGloballyPositioned { coords ->
                if (coords.isAttached) rootBounds = coords.boundsInRoot()
            }
            .testTag("call_tree_canvas")
    ) {
        // Tree Connector Lines Layer
        Canvas(modifier = Modifier.matchParentSize()) {
            if (rootBounds == Rect.Zero) return@Canvas
            nodes.forEach { child ->
                val parentId = child.parentId ?: return@forEach
                val parentRect = nodeRects[parentId]?.translate(-rootBounds.left, -rootBounds.top) ?: return@forEach
                val childRect = nodeRects[child.id]?.translate(-rootBounds.left, -rootBounds.top) ?: return@forEach

                val start = Offset(parentRect.left + 16f, parentRect.bottom)
                val end = Offset(childRect.left, childRect.center.y)
                val elbow = Offset(start.x, end.y)

                val path = Path().apply {
                    moveTo(start.x, start.y)
                    lineTo(elbow.x, elbow.y - 8f)
                    quadraticTo(elbow.x, elbow.y, elbow.x + 8f, elbow.y)
                    lineTo(end.x, end.y)
                }
                drawPath(
                    path = path,
                    color = if (child.isActive) activeLineColor else lineColor,
                    style = Stroke(width = if (child.isActive) 3f else 2f, cap = StrokeCap.Round)
                )
            }
        }

        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            nodes.forEach { node ->
                val indentDp = (node.depth * 28).dp
                Row(
                    modifier = Modifier.padding(start = indentDp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CallTreeNodeTile(
                        node = node,
                        modifier = Modifier.onGloballyPositioned { coords ->
                            if (coords.isAttached) {
                                nodeRects[node.id] = coords.boundsInRoot()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CallTreeNodeTile(
    node: CallTreeNode,
    modifier: Modifier = Modifier
) {
    val bgColor = when {
        node.isActive -> MaterialTheme.colorScheme.primaryContainer
        node.isCompleted -> MaterialTheme.colorScheme.surfaceContainerLow
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val borderColor = when {
        node.isActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }
    val titleColor = if (node.isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bgColor)
            .border(width = if (node.isActive) 1.5.dp else 1.dp, color = borderColor, shape = RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Status Indicator Dot / Icon
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(
                    when {
                        node.isActive -> MaterialTheme.colorScheme.primary
                        node.isCompleted -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceContainerHighest
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            when {
                node.isActive -> Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Active call",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(12.dp)
                )
                node.isCompleted -> Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Returned",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(11.dp)
                )
            }
        }

        Text(
            text = "${node.functionName}(${node.argsSummary})",
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (node.isActive) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp
            ),
            color = titleColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (node.returnValue != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "→ ${node.returnValue}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        } else if (node.isActive) {
            Text(
                text = "L${node.callLine}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp
                ),
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}
