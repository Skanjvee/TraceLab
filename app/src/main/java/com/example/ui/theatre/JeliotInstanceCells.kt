package com.example.ui.theatre

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.ExecutionMemoryModel
import com.example.engine.HeapArraySnapshot
import com.example.engine.HeapDictSnapshot
import com.example.engine.HeapInstanceSnapshot
import com.example.engine.HeapObjectSnapshot
import com.example.engine.HeapPrimitiveBoxSnapshot
import com.example.engine.HeapSetSnapshot
import com.example.engine.MemoryRegion
import com.example.engine.MutabilityKind
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors

/**
 * Clean precision engineering renderers for Jeliot 3's Instance & Array Area (Bottom-Right).
 * Supports C++ heap/stack objects & 1D/2D arrays, Java heap instances & arrays,
 * and Python mutable/immutable PyObjects (lists, dicts, sets, tuples, primitives).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InstanceAndArrayList(
    memoryModel: ExecutionMemoryModel,
    heapObjects: List<HeapObjectSnapshot>,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry,
    modifier: Modifier = Modifier
) {
    if (heapObjects.isEmpty()) return

    val primitives = heapObjects.filterIsInstance<HeapPrimitiveBoxSnapshot>()
    val structured = heapObjects.filterNot { it is HeapPrimitiveBoxSnapshot }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        structured.forEach { obj ->
            when (obj) {
                is HeapArraySnapshot -> PrecisionArrayCellBlock(obj = obj, showMemoryAddresses = showMemoryAddresses, registry = registry)
                is HeapInstanceSnapshot -> PrecisionInstanceBlock(obj = obj, showMemoryAddresses = showMemoryAddresses, registry = registry)
                is HeapDictSnapshot -> PrecisionDictBlock(obj = obj, showMemoryAddresses = showMemoryAddresses, registry = registry)
                is HeapSetSnapshot -> PrecisionSetBlock(obj = obj, showMemoryAddresses = showMemoryAddresses, registry = registry)
                is HeapPrimitiveBoxSnapshot -> Unit
            }
        }

        // Compact FlowRow for Python immutable PyObject boxes or C++ `new int` boxes
        if (primitives.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                primitives.forEach { prim ->
                    PrecisionPrimitiveBox(obj = prim, showMemoryAddresses = showMemoryAddresses, registry = registry)
                }
            }
        }
    }
}

@Composable
private fun HeapHeaderRow(
    address: String,
    showMemoryAddresses: Boolean,
    typeName: String,
    region: MemoryRegion,
    mutability: MutabilityKind,
    refCount: Int,
    isDeallocated: Boolean,
    showPythonMeta: Boolean
) {
    val syntaxColors = LocalSyntaxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = typeName,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    textDecoration = if (isDeallocated) TextDecoration.LineThrough else TextDecoration.None
                ),
                color = if (isDeallocated) MaterialTheme.colorScheme.error else syntaxColors.heapAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (showMemoryAddresses) {
                Text(
                    text = address,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (isDeallocated) {
                TagLabel("FREED", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            } else if (showPythonMeta) {
                TagLabel(
                    text = if (mutability == MutabilityKind.MUTABLE) "MUT" else "IMM",
                    bg = MaterialTheme.colorScheme.surfaceContainerHighest,
                    fg = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (refCount > 1) {
                    TagLabel(
                        text = "${refCount}×",
                        bg = MaterialTheme.colorScheme.secondaryContainer,
                        fg = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            } else if (region == MemoryRegion.STACK_OBJECT) {
                TagLabel("STACK", MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun PrecisionArrayCellBlock(
    obj: HeapArraySnapshot,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry
) {
    val motion = LocalExpressiveMotion.current
    val borderColor by animateColorAsState(
        targetValue = when {
            obj.isDeallocated -> MaterialTheme.colorScheme.error
            obj.isHighlighted -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = motion.effectsSpec(),
        label = "arrBorder"
    )
    val shape = RoundedCornerShape(6.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (obj.isDeallocated) 0.52f else 1f)
            .registerTheatreNode(registry, "heap:${obj.address}")
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(width = if (obj.isHighlighted) 1.5.dp else 1.dp, color = borderColor, shape = shape)
    ) {
        HeapHeaderRow(
            address = obj.address,
            showMemoryAddresses = showMemoryAddresses,
            typeName = "${obj.typeName}[${obj.matrixRows?.size ?: obj.elements.size}]",
            region = obj.region,
            mutability = obj.mutability,
            refCount = obj.refCount,
            isDeallocated = obj.isDeallocated,
            showPythonMeta = obj.region == MemoryRegion.PYTHON_OBJECT_SPACE
        )

        val hScroll = rememberScrollState()
        if (obj.matrixRows != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                obj.matrixRows.forEachIndexed { r, rowVals ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "[$r]",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.width(24.dp)
                        )
                        rowVals.forEachIndexed { c, cellVal ->
                            val isHit = obj.highlightedIndex == r && (obj.highlightedCol == null || obj.highlightedCol == c)
                            ArrayCellBox(indexLabel = "$c", valueText = cellVal.display(), isHighlighted = isHit)
                        }
                    }
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(hScroll)
                    .padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                obj.elements.forEachIndexed { idx, el ->
                    ArrayCellBox(
                        indexLabel = "$idx",
                        valueText = el.display(),
                        isHighlighted = obj.highlightedIndex == idx
                    )
                }
            }
        }
    }
}

@Composable
private fun ArrayCellBox(
    indexLabel: String,
    valueText: String,
    isHighlighted: Boolean
) {
    val bg = if (isHighlighted) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLowest
    }
    val fg = if (isHighlighted) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .widthIn(min = 38.dp)
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .border(
                width = if (isHighlighted) 1.5.dp else 1.dp,
                color = if (isHighlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(5.dp)
            )
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(
            text = valueText,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (isHighlighted) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp
            ),
            color = fg,
            maxLines = 1
        )
        Text(
            text = indexLabel,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
        )
    }
}

@Composable
private fun PrecisionInstanceBlock(
    obj: HeapInstanceSnapshot,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry
) {
    val motion = LocalExpressiveMotion.current
    val borderColor by animateColorAsState(
        targetValue = when {
            obj.isDeallocated -> MaterialTheme.colorScheme.error
            obj.isHighlighted -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = motion.effectsSpec(),
        label = "instBorder"
    )
    val shape = RoundedCornerShape(6.dp)
    val headerTitle = if (obj.superClass != null) "${obj.typeName} : ${obj.superClass}" else obj.typeName

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (obj.isDeallocated) 0.52f else 1f)
            .registerTheatreNode(registry, "heap:${obj.address}")
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(width = if (obj.isHighlighted) 1.5.dp else 1.dp, color = borderColor, shape = shape)
    ) {
        HeapHeaderRow(
            address = obj.address,
            showMemoryAddresses = showMemoryAddresses,
            typeName = headerTitle,
            region = obj.region,
            mutability = obj.mutability,
            refCount = obj.refCount,
            isDeallocated = obj.isDeallocated,
            showPythonMeta = obj.region == MemoryRegion.PYTHON_OBJECT_SPACE
        )

        if (obj.fields.isEmpty()) {
            Text(
                text = "(no fields)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
            )
        } else {
            obj.fields.entries.forEachIndexed { idx, (fieldName, fieldVal) ->
                if (idx > 0) {
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                }
                val isHit = obj.highlightedField == fieldName
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (isHit) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                            else MaterialTheme.colorScheme.surfaceContainerLowest
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = fieldName,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = fieldVal.display(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = if (isHit) FontWeight.Bold else FontWeight.SemiBold
                        ),
                        color = if (isHit) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun PrecisionDictBlock(
    obj: HeapDictSnapshot,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry
) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .registerTheatreNode(registry, "heap:${obj.address}")
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = if (obj.isHighlighted) 1.5.dp else 1.dp,
                color = if (obj.isHighlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
    ) {
        HeapHeaderRow(
            address = obj.address,
            showMemoryAddresses = showMemoryAddresses,
            typeName = "dict(${obj.entries.size})",
            region = obj.region,
            mutability = obj.mutability,
            refCount = obj.refCount,
            isDeallocated = obj.isDeallocated,
            showPythonMeta = true
        )
        obj.entries.forEachIndexed { idx, (k, v) ->
            if (idx > 0) HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            val isHit = obj.highlightedKey == k.display().trim('"')
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isHit) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f) else MaterialTheme.colorScheme.surfaceContainerLowest)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = k.display(),
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = v.display(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrecisionSetBlock(
    obj: HeapSetSnapshot,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry
) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .registerTheatreNode(registry, "heap:${obj.address}")
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(
                width = if (obj.isHighlighted) 1.5.dp else 1.dp,
                color = if (obj.isHighlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
    ) {
        HeapHeaderRow(
            address = obj.address,
            showMemoryAddresses = showMemoryAddresses,
            typeName = "set(${obj.elements.size})",
            region = obj.region,
            mutability = obj.mutability,
            refCount = obj.refCount,
            isDeallocated = obj.isDeallocated,
            showPythonMeta = true
        )
        FlowRow(
            modifier = Modifier.padding(6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            obj.elements.forEach { el ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = el.display(),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun PrecisionPrimitiveBox(
    obj: HeapPrimitiveBoxSnapshot,
    showMemoryAddresses: Boolean,
    registry: TheatreNodeRegistry
) {
    val shape = RoundedCornerShape(6.dp)
    val bg = if (obj.isHighlighted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    val border = if (obj.isHighlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = Modifier
            .alpha(if (obj.isDeallocated) 0.45f else 1f)
            .registerTheatreNode(registry, "heap:${obj.address}")
            .clip(shape)
            .background(bg)
            .border(width = if (obj.isHighlighted) 1.5.dp else 1.dp, color = border, shape = shape)
            .padding(horizontal = 7.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = obj.typeName,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.5.sp
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = obj.value.display(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp
            ),
            color = if (obj.isHighlighted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
        )
        if (showMemoryAddresses) {
            Text(
                text = obj.address,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
        if (obj.refCount > 1) {
            Text(
                text = "×${obj.refCount}",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

@Composable
private fun TagLabel(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
            color = fg
        )
    }
}
