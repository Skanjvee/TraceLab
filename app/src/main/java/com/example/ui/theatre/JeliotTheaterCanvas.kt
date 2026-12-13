package com.example.ui.theatre

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BindingKind
import com.example.engine.ConstantActor
import com.example.engine.ControlFlowState
import com.example.engine.ExecutionMemoryModel
import com.example.engine.ExecutionSnapshot
import com.example.engine.ExpressionTheatreState
import com.example.engine.StackFrameSnapshot
import com.example.engine.StaticClassSnapshot
import com.example.engine.VariableSlot
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalExpressiveMotion
import com.example.ui.theme.LocalSyntaxColors

/**
 * Jeliot 3 Unified 4-Quadrant Theater Canvas.
 *
 * Fixed spatial layout separated solely by crisp 1.dp outlineVariant hairline dividers:
 *  +----------------------------------+----------------------------------+
 *  |  METHOD AREA (Top-Left)          |  EXPRESSION EVALUATION (Top-Rt)  |
 *  |  Active Call Stack Frames        |  Micro-step Operator Workbench   |
 *  +----------------------------------+----------------------------------+
 *  |  CONSTANT & STATIC AREA (Bot-L)  |  INSTANCE & ARRAY AREA (Bot-Rt)  |
 *  |  Spawned Literals & Globals      |  Heap Objects, Structs & Arrays  |
 *  +----------------------------------+----------------------------------+
 *
 * Overlaid with:
 * 1. TheatreConnectionOverlay — Smooth cubic Bezier pointer & reference arrows.
 * 2. TheatreActorFlightOverlay — Spring-animated value pills flying across quadrants.
 */
@Composable
fun JeliotTheaterCanvas(
    snapshot: ExecutionSnapshot,
    playbackSpeed: Float,
    modifier: Modifier = Modifier
) {
    val syntaxColors = LocalSyntaxColors.current
    val registry = remember { TheatreNodeRegistry() }
    var inspectedNodeId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(snapshot.memoryModel) {
        registry.nodeBounds.clear()
        inspectedNodeId = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .onGloballyPositioned { registry.updateStageRoot(it) }
            .testTag("jeliot_4quadrant_canvas")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TOP HALF (~54%): Method Area (Top-Left) | Expression Evaluation Area (Top-Right)
            Row(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxWidth()
            ) {
                QuadrantPane(
                    title = "Method Area",
                    subtitle = snapshot.memoryModel.stackTitle,
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                        .registerTheatreNode(registry, "quad:method")
                        .testTag("quadrant_method_area")
                ) {
                    MethodAreaContent(
                        memoryModel = snapshot.memoryModel,
                        frames = snapshot.callStack,
                        inspectedNodeId = inspectedNodeId,
                        onInspectToggle = { id -> inspectedNodeId = if (inspectedNodeId == id) null else id },
                        registry = registry
                    )
                }

                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                QuadrantPane(
                    title = "Expression Evaluation",
                    subtitle = snapshot.expressionStage?.badge ?: snapshot.controlFlow?.kind,
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                        .registerTheatreNode(registry, "quad:eval")
                        .testTag("quadrant_expression_area")
                ) {
                    ExpressionEvaluationContent(
                        expressionStage = snapshot.expressionStage,
                        controlFlow = snapshot.controlFlow,
                        stepIndex = snapshot.stepIndex,
                        registry = registry
                    )
                }
            }

            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant
            )

            // BOTTOM HALF (~46%): Constant & Static Area (Bottom-Left) | Instance & Array Area (Bottom-Right)
            Row(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxWidth()
            ) {
                QuadrantPane(
                    title = "Constant & Static Area",
                    subtitle = if (snapshot.staticClasses.isNotEmpty() || snapshot.globalVariables.isNotEmpty()) {
                        "Literals & Static"
                    } else {
                        "Literals"
                    },
                    modifier = Modifier
                        .weight(0.46f)
                        .fillMaxHeight()
                        .registerTheatreNode(registry, "quad:const")
                        .testTag("quadrant_constant_area")
                ) {
                    ConstantAndStaticContent(
                        constants = snapshot.spawnedConstants,
                        globalVariables = snapshot.globalVariables,
                        staticClasses = snapshot.staticClasses,
                        inspectedNodeId = inspectedNodeId,
                        onInspectToggle = { id -> inspectedNodeId = if (inspectedNodeId == id) null else id },
                        registry = registry
                    )
                }

                VerticalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant
                )

                QuadrantPane(
                    title = "Instance & Array Area",
                    subtitle = snapshot.memoryModel.heapTitle,
                    modifier = Modifier
                        .weight(0.54f)
                        .fillMaxHeight()
                        .registerTheatreNode(registry, "quad:instance")
                        .testTag("quadrant_instance_area")
                ) {
                    InstanceAndArrayList(
                        memoryModel = snapshot.memoryModel,
                        heapObjects = snapshot.heap,
                        registry = registry
                    )
                }
            }
        }

        // Layer 2: Live Smooth Cubic Bezier Pointer & Reference Arrows
        TheatreConnectionOverlay(
            registry = registry,
            links = snapshot.links,
            cppPointerColor = syntaxColors.cppBadge,
            cppRefColor = syntaxColors.heapAccent,
            pythonBindingColor = syntaxColors.pythonBadge,
            javaRefColor = syntaxColors.javaBadge,
            modifier = Modifier.matchParentSize()
        )

        // Layer 3: Spring-Animated Value Token Flights across Quadrants
        TheatreActorFlightOverlay(
            stepIndex = snapshot.stepIndex,
            actorFlow = snapshot.actorFlow,
            registry = registry,
            playbackSpeed = playbackSpeed,
            modifier = Modifier.matchParentSize()
        )
    }
}

@Composable
private fun QuadrantPane(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val scroll = rememberScrollState()
    Column(modifier = modifier) {
        // Subtle, clean quadrant header label — no heavy card chrome
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontSize = 10.sp,
                    letterSpacing = 0.8.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(start = 10.dp, end = 10.dp, bottom = 10.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun MethodAreaContent(
    memoryModel: ExecutionMemoryModel,
    frames: List<StackFrameSnapshot>,
    inspectedNodeId: String?,
    onInspectToggle: (String) -> Unit,
    registry: TheatreNodeRegistry
) {
    val motion = LocalExpressiveMotion.current
    if (frames.isEmpty()) {
        Text(
            text = "No active call frames",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.padding(vertical = 12.dp)
        )
        return
    }

    // Active frame on top (classic debugger/Jeliot focus), parent caller frames below slightly dimmed
    val orderedFrames = frames.asReversed()
    val activeFrameId = frames.last().id

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motion.spatialSpec()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        orderedFrames.forEach { frame ->
            val isActive = frame.id == activeFrameId
            val frameBg = if (isActive) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            }
            val frameShape = RoundedCornerShape(8.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .alpha(if (isActive) 1f else 0.68f)
                    .clip(frameShape)
                    .background(frameBg)
                    .border(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant,
                        shape = frameShape
                    )
                    .padding(8.dp)
                    .animateContentSize(animationSpec = motion.fastSpatialSpec()),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Frame signature header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(14.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (isActive) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                        Text(
                            text = frame.functionName,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    if (frame.returnValue != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .padding(horizontal = 6.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "ret ${frame.returnValue.display()}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    } else if (frame.depth > 0) {
                        Text(
                            text = "depth ${frame.depth}",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (frame.variables.isEmpty()) {
                    Text(
                        text = "no local variables",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 9.dp)
                    )
                } else {
                    frame.variables.forEach { slot ->
                        StructuredVariableCell(
                            slot = slot,
                            showCppAddressSubtitle = memoryModel == ExecutionMemoryModel.CPP_MEMORY_MODEL,
                            isInspected = inspectedNodeId == slot.nodeId,
                            onTapInspect = { onInspectToggle(slot.nodeId) },
                            registry = registry
                        )
                    }
                }
            }
        }
    }
}

/**
 * Structured Jeliot 3 variable cell: `[Type] [Name] | [Value]`
 * Crisp 6.dp precision corners, tonal highlight on write/create, subtle C++ address subtitle,
 * and tap-to-inspect metadata line.
 */
@Composable
private fun StructuredVariableCell(
    slot: VariableSlot,
    showCppAddressSubtitle: Boolean,
    isInspected: Boolean,
    onTapInspect: () -> Unit,
    registry: TheatreNodeRegistry
) {
    val motion = LocalExpressiveMotion.current
    val syntaxColors = LocalSyntaxColors.current
    val isActive = slot.isHighlighted || slot.justCreated || slot.justUpdated

    val cellBg by animateColorAsState(
        targetValue = when {
            slot.justCreated -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
            slot.justUpdated || slot.isHighlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
            else -> MaterialTheme.colorScheme.surfaceContainerLowest
        },
        animationSpec = motion.effectsSpec(),
        label = "varCellBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        animationSpec = motion.effectsSpec(),
        label = "varCellBorder"
    )

    val valueDisplay = when (slot.bindingKind) {
        BindingKind.CPP_REFERENCE_ALIAS -> "&${slot.aliasTargetLabel ?: ""} (${slot.value.display()})"
        BindingKind.CPP_POINTER -> slot.value.display()
        BindingKind.PYTHON_NAME_BINDING, BindingKind.JAVA_OBJECT_REF -> slot.targetAddress ?: slot.value.display()
        BindingKind.DIRECT_VALUE -> slot.value.display()
    }

    val shape = RoundedCornerShape(6.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .registerTheatreNode(registry, slot.nodeId)
            .clip(shape)
            .background(cellBg)
            .border(width = if (isActive) 1.5.dp else 1.dp, color = borderColor, shape = shape)
            .clickable(onClick = onTapInspect)
            .testTag("var_cell_${slot.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 7.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left section: [Type] [Name]
            Row(
                modifier = Modifier.weight(1.05f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = slot.typeName,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp
                    ),
                    color = syntaxColors.typeName,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = slot.name,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Crisp cell divider `|`
            Box(
                modifier = Modifier
                    .padding(horizontal = 6.dp)
                    .width(1.dp)
                    .height(14.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant)
            )

            // Right section: [Value]
            Column(
                modifier = Modifier.weight(0.95f),
                horizontalAlignment = Alignment.End
            ) {
                Text(
                    text = valueDisplay,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        fontSize = 11.5.sp
                    ),
                    color = when {
                        slot.bindingKind == BindingKind.CPP_POINTER -> syntaxColors.cppBadge
                        slot.bindingKind == BindingKind.CPP_REFERENCE_ALIAS -> syntaxColors.heapAccent
                        isActive -> MaterialTheme.colorScheme.onPrimaryContainer
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (showCppAddressSubtitle && slot.memoryAddress != null) {
                    Text(
                        text = slot.memoryAddress,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                    )
                }
            }
        }

        // Expandable Tap-to-Inspect Technical Details
        AnimatedVisibility(
            visible = isInspected,
            enter = expandVertically(motion.fastSpatialSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec())
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 7.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val meta = buildString {
                    append(slot.role.name.lowercase())
                    if (slot.memoryAddress != null) append(" · addr ${slot.memoryAddress}")
                    if (slot.targetAddress != null) append(" · → ${slot.targetAddress}")
                    if (slot.previousValue != null) append(" · prev ${slot.previousValue.display()}")
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.5.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun ExpressionEvaluationContent(
    expressionStage: ExpressionTheatreState?,
    controlFlow: ControlFlowState?,
    stepIndex: Int,
    registry: TheatreNodeRegistry
) {
    val motion = LocalExpressiveMotion.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .registerTheatreNode(registry, "quad:eval:stage"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (expressionStage == null && controlFlow == null) {
            Spacer(Modifier.height(14.dp))
            Text(
                text = "Expression tokens animate here as statements evaluate",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
            )
            return
        }

        // Animated micro-step workbench using M3E spring physics
        AnimatedContent(
            targetState = Triple(stepIndex, expressionStage, controlFlow),
            transitionSpec = {
                (fadeIn(motion.effectsSpec()) + scaleIn(initialScale = 0.94f, animationSpec = motion.spatialSpec())) togetherWith
                    fadeOut(motion.effectsSpec())
            },
            label = "exprWorkbench"
        ) { (_, stage, cf) ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (stage != null) {
                    // Active sub-expression formula line
                    Text(
                        text = stage.expressionText,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Operands + Operator -> Result Morph Row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (stage.leftOperand != null) {
                            ActorCellChip(
                                text = stage.leftOperand,
                                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                                content = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(6.dp))
                        }

                        if (stage.operator != null) {
                            val syntaxColors = LocalSyntaxColors.current
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(syntaxColors.constActiveBg)
                                    .border(1.dp, syntaxColors.constActiveBorder.copy(alpha = 0.65f), RoundedCornerShape(5.dp))
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = stage.operator,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = syntaxColors.constActiveText
                                )
                            }
                            Spacer(Modifier.width(6.dp))
                        }

                        if (stage.rightOperand != null) {
                            ActorCellChip(
                                text = stage.rightOperand,
                                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                                content = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.width(6.dp))
                        }

                        if (stage.oldValueText != null && stage.leftOperand == null) {
                            ActorCellChip(
                                text = stage.oldValueText,
                                container = MaterialTheme.colorScheme.surfaceContainerHigh,
                                content = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(6.dp))
                        }

                        Text(
                            text = "→",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(6.dp))

                        ActorCellChip(
                            text = stage.resultText,
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                            emphasized = true
                        )
                    }

                    if (!stage.targetName.isNullOrBlank()) {
                        Text(
                            text = "target: ${stage.targetName}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.5.sp
                            ),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Control-flow condition / branch decision strip
                if (cf != null) {
                    val branchColor = when (cf.branchTaken) {
                        true -> MaterialTheme.colorScheme.secondaryContainer
                        false -> MaterialTheme.colorScheme.errorContainer
                        null -> MaterialTheme.colorScheme.surfaceContainerHigh
                    }
                    val branchTextColor = when (cf.branchTaken) {
                        true -> MaterialTheme.colorScheme.onSecondaryContainer
                        false -> MaterialTheme.colorScheme.onErrorContainer
                        null -> MaterialTheme.colorScheme.onSurface
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(branchColor)
                            .padding(horizontal = 9.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${cf.kind}: ${cf.expression}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = branchTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = cf.decisionLabel,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = branchTextColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActorCellChip(
    text: String,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    emphasized: Boolean = false
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(container)
            .border(
                width = if (emphasized) 1.5.dp else 1.dp,
                color = if (emphasized) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(6.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = if (emphasized) FontWeight.Bold else FontWeight.Medium,
                fontSize = 12.sp
            ),
            color = content,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConstantAndStaticContent(
    constants: List<ConstantActor>,
    globalVariables: List<VariableSlot>,
    staticClasses: List<StaticClassSnapshot>,
    inspectedNodeId: String?,
    onInspectToggle: (String) -> Unit,
    registry: TheatreNodeRegistry
) {
    val syntaxColors = LocalSyntaxColors.current
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Spawned Literal Constants (10, 25, 42, "Nova")
        if (constants.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                constants.forEach { c ->
                    val bg = if (c.isActive) {
                        syntaxColors.constActiveBg
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLow
                    }
                    val fg = if (c.isActive) {
                        syntaxColors.constActiveText
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                    val subFg = if (c.isActive) {
                        syntaxColors.constActiveSubtext
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    val shape = RoundedCornerShape(6.dp)
                    Row(
                        modifier = Modifier
                            .registerTheatreNode(registry, c.nodeId)
                            .clip(shape)
                            .background(bg)
                            .border(
                                width = if (c.isActive) 1.5.dp else 1.dp,
                                color = if (c.isActive) syntaxColors.constActiveBorder else MaterialTheme.colorScheme.outlineVariant,
                                shape = shape
                            )
                            .padding(horizontal = 7.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = c.typeName,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = subFg
                        )
                        Text(
                            text = c.valueText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp
                            ),
                            color = fg
                        )
                    }
                }
            }
        }

        // Static Class Fields (Java static fields)
        staticClasses.forEach { cls ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerLow)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(6.dp))
                    .padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "static ${cls.className}",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                cls.fields.forEach { slot ->
                    StructuredVariableCell(
                        slot = slot,
                        showCppAddressSubtitle = false,
                        isInspected = inspectedNodeId == slot.nodeId,
                        onTapInspect = { onInspectToggle(slot.nodeId) },
                        registry = registry
                    )
                }
            }
        }

        // C++ Global Variables
        if (globalVariables.isNotEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "GLOBALS",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                globalVariables.forEach { slot ->
                    StructuredVariableCell(
                        slot = slot,
                        showCppAddressSubtitle = true,
                        isInspected = inspectedNodeId == slot.nodeId,
                        onTapInspect = { onInspectToggle(slot.nodeId) },
                        registry = registry
                    )
                }
            }
        }

        if (constants.isEmpty() && globalVariables.isEmpty() && staticClasses.isEmpty()) {
            Text(
                text = "Literals and static/global values spawn here",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f),
                modifier = Modifier.padding(vertical = 10.dp)
            )
        }
    }
}
