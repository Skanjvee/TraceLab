package com.example.engine

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sqrt

class StepInterpreter {

    private class ReturnSignal(val value: RuntimeValue) : RuntimeException()
    private class BreakSignal : RuntimeException()
    private class ContinueSignal : RuntimeException()
    private class NeedInputSignal(val prompt: String) : RuntimeException()
    private class ThrownExceptionSignal(val typeName: String, override val message: String, val line: Int) : RuntimeException(message)
    private class RuntimeEvalException(val line: Int, override val message: String) : RuntimeException(message)

    private data class MutableVar(
        val nodeId: String,
        val name: String,
        var typeName: String,
        var value: RuntimeValue,
        var previousValue: RuntimeValue? = null,
        val memoryAddress: String? = null,
        val role: VariableRole = VariableRole.LOCAL,
        var bindingKind: BindingKind = BindingKind.DIRECT_VALUE,
        var aliasTarget: MutableVar? = null
    ) {
        fun resolvedValue(): RuntimeValue = aliasTarget?.resolvedValue() ?: value
        fun resolvedAddress(): String? = aliasTarget?.resolvedAddress() ?: memoryAddress
    }

    private data class MutableFrame(
        val id: Int,
        val functionName: String,
        val callLine: Int,
        val depth: Int,
        val vars: LinkedHashMap<String, MutableVar> = LinkedHashMap(),
        val globalNames: MutableSet<String> = mutableSetOf(),
        val stackOwnedObjects: MutableList<String> = mutableListOf(),
        var returnValue: RuntimeValue? = null
    )

    private sealed interface MutableHeapObject {
        val address: String
        val typeName: String
        val mutability: MutabilityKind
        val region: MemoryRegion
        var isDeallocated: Boolean
        fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int? = null,
            highlightCol: Int? = null,
            highlightField: String? = null,
            prevFieldVal: String? = null,
            refCount: Int = 1
        ): HeapObjectSnapshot
    }

    private class MutableHeapArray(
        override val address: String,
        override val typeName: String,
        val elements: MutableList<RuntimeValue>,
        override val mutability: MutabilityKind,
        override val region: MemoryRegion,
        override var isDeallocated: Boolean = false
    ) : MutableHeapObject {
        override fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int?,
            highlightCol: Int?,
            highlightField: String?,
            prevFieldVal: String?,
            refCount: Int
        ): HeapObjectSnapshot = HeapArraySnapshot(
            address = address,
            typeName = typeName,
            elements = elements.toList(),
            highlightedIndex = highlightIdx,
            highlightedCol = highlightCol,
            mutability = mutability,
            region = region,
            isDeallocated = isDeallocated,
            isHighlighted = isHighlighted,
            refCount = refCount
        )
    }

    private class MutableHeapDict(
        override val address: String,
        val entries: LinkedHashMap<String, Pair<RuntimeValue, RuntimeValue>>,
        override val region: MemoryRegion = MemoryRegion.PYTHON_OBJECT_SPACE,
        override var isDeallocated: Boolean = false
    ) : MutableHeapObject {
        override val typeName: String = "dict"
        override val mutability: MutabilityKind = MutabilityKind.MUTABLE
        override fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int?,
            highlightCol: Int?,
            highlightField: String?,
            prevFieldVal: String?,
            refCount: Int
        ): HeapObjectSnapshot = HeapDictSnapshot(
            address = address,
            typeName = typeName,
            entries = entries.values.toList(),
            highlightedKey = highlightField,
            region = region,
            isDeallocated = isDeallocated,
            isHighlighted = isHighlighted,
            refCount = refCount
        )
    }

    private class MutableHeapSet(
        override val address: String,
        val elements: LinkedHashMap<String, RuntimeValue>,
        override val region: MemoryRegion = MemoryRegion.PYTHON_OBJECT_SPACE,
        override var isDeallocated: Boolean = false
    ) : MutableHeapObject {
        override val typeName: String = "set"
        override val mutability: MutabilityKind = MutabilityKind.MUTABLE
        override fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int?,
            highlightCol: Int?,
            highlightField: String?,
            prevFieldVal: String?,
            refCount: Int
        ): HeapObjectSnapshot = HeapSetSnapshot(
            address = address,
            typeName = typeName,
            elements = elements.values.toList(),
            highlightedValue = highlightField,
            region = region,
            isDeallocated = isDeallocated,
            isHighlighted = isHighlighted,
            refCount = refCount
        )
    }

    private class MutableHeapInstance(
        override val address: String,
        override val typeName: String,
        val superClass: String?,
        val fields: LinkedHashMap<String, RuntimeValue>,
        override val mutability: MutabilityKind = MutabilityKind.MUTABLE,
        override val region: MemoryRegion,
        override var isDeallocated: Boolean = false
    ) : MutableHeapObject {
        override fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int?,
            highlightCol: Int?,
            highlightField: String?,
            prevFieldVal: String?,
            refCount: Int
        ): HeapObjectSnapshot = HeapInstanceSnapshot(
            address = address,
            typeName = typeName,
            superClass = superClass,
            fields = LinkedHashMap(fields),
            highlightedField = highlightField,
            previousFieldValue = prevFieldVal,
            mutability = mutability,
            region = region,
            isDeallocated = isDeallocated,
            isHighlighted = isHighlighted,
            refCount = refCount
        )
    }

    private class MutableHeapPrimitive(
        override val address: String,
        override val typeName: String,
        var value: RuntimeValue,
        var previousValue: RuntimeValue? = null,
        override val mutability: MutabilityKind,
        override val region: MemoryRegion,
        override var isDeallocated: Boolean = false
    ) : MutableHeapObject {
        override fun snapshot(
            isHighlighted: Boolean,
            highlightIdx: Int?,
            highlightCol: Int?,
            highlightField: String?,
            prevFieldVal: String?,
            refCount: Int
        ): HeapObjectSnapshot = HeapPrimitiveBoxSnapshot(
            address = address,
            typeName = typeName,
            value = value,
            previousValue = previousValue,
            mutability = mutability,
            region = region,
            isDeallocated = isDeallocated,
            isHighlighted = isHighlighted,
            refCount = refCount
        )
    }

    private val maxSteps = 1600
    private val maxStackDepth = 40

    fun executeTrace(
        code: String,
        language: CodeLanguage,
        suppliedInputs: List<String> = emptyList(),
        maxStepsLimit: Int = maxSteps
    ): ExecutionTraceResult {
        val sourceLines = code.lines()
        val memoryModel = memoryModelFor(language)
        val program = try {
            when (language) {
                CodeLanguage.PYTHON -> PythonParser(PythonTokenizer(code).tokenize()).parseProgram()
                CodeLanguage.CPP -> CLikeParser(CLikeTokenizer(code).tokenize(), CodeLanguage.CPP).parseProgram()
                CodeLanguage.JAVA -> CLikeParser(CLikeTokenizer(code).tokenize(), CodeLanguage.JAVA).parseProgram()
            }
        } catch (e: ParseException) {
            val evt = ExecutionEvent(
                id = 1,
                type = ExecutionEventType.EXCEPTION_RAISED,
                line = e.line,
                language = language,
                summary = "Syntax error on line ${e.line}: ${e.message}"
            )
            return ExecutionTraceResult(
                snapshots = listOf(
                    ExecutionSnapshot(
                        stepIndex = 0,
                        line = e.line,
                        kind = StepKind.ERROR,
                        event = evt,
                        memoryModel = memoryModel,
                        sourceLineText = sourceLines.getOrNull(e.line - 1)?.trim().orEmpty(),
                        narration = evt.summary,
                        callStack = emptyList(),
                        heap = emptyList(),
                        expressionStage = null,
                        consoleEntries = listOf(
                            ConsoleEntry(1, "SyntaxError (line ${e.line}): ${e.message}", ConsoleEntryType.ERROR)
                        ),
                        errorMessage = e.message
                    )
                ),
                events = listOf(evt),
                errorMessage = e.message,
                completed = false
            )
        }

        return TraceSession(program, sourceLines, suppliedInputs, maxStepsLimit.coerceIn(100, 10000), maxStackDepth).run()
    }

    private fun memoryModelFor(language: CodeLanguage): ExecutionMemoryModel = when (language) {
        CodeLanguage.CPP -> ExecutionMemoryModel.CPP_MEMORY_MODEL
        CodeLanguage.PYTHON -> ExecutionMemoryModel.PYTHON_BINDING_MODEL
        CodeLanguage.JAVA -> ExecutionMemoryModel.JAVA_REFERENCE_MODEL
    }

    private class TraceSession(
        private val program: Program,
        private val sourceLines: List<String>,
        private val inputs: List<String>,
        private val maxSteps: Int,
        private val maxStackDepth: Int
    ) {
        private val memoryModel = when (program.language) {
            CodeLanguage.CPP -> ExecutionMemoryModel.CPP_MEMORY_MODEL
            CodeLanguage.PYTHON -> ExecutionMemoryModel.PYTHON_BINDING_MODEL
            CodeLanguage.JAVA -> ExecutionMemoryModel.JAVA_REFERENCE_MODEL
        }

        private val snapshots = mutableListOf<ExecutionSnapshot>()
        private val events = mutableListOf<ExecutionEvent>()
        private val globalVars = LinkedHashMap<String, MutableVar>()
        private val staticClassFields = LinkedHashMap<String, LinkedHashMap<String, MutableVar>>()
        private val callStack = mutableListOf<MutableFrame>()
        private val heap = LinkedHashMap<String, MutableHeapObject>()
        private val consoleEntries = mutableListOf<ConsoleEntry>()
        private val callTreeNodes = mutableListOf<CallTreeNode>()
        private val activeCallTreeStack = mutableListOf<Int>()
        private val recentConstants = mutableListOf<ConstantActor>()
        private val evalSourceRefs = mutableListOf<ActorTokenRef>()

        private val classMap = program.classes.associateBy { it.name }
        private val funcMap = program.functions
            .filter { it.body.isNotEmpty() }
            .associateBy { it.name }

        private var nextFrameId = 1
        private var nextCallTreeId = 1
        private var nextConstId = 1
        private var nextEventId = 1
        private var nextConsoleId = 1
        private var nextStackAddr = 0x7FF0
        private var nextHeapAddr = when (program.language) {
            CodeLanguage.CPP -> 0x2000
            CodeLanguage.PYTHON -> 0x101
            CodeLanguage.JAVA -> 0x301
        }
        private var inputCursor = 0

        private fun pushCallTreeNode(functionName: String, argsSummary: String, callLine: Int, depth: Int): Int {
            val parentId = activeCallTreeStack.lastOrNull()
            // Mark previous active node inactive
            for (idx in callTreeNodes.indices) {
                if (callTreeNodes[idx].isActive) {
                    callTreeNodes[idx] = callTreeNodes[idx].copy(isActive = false)
                }
            }
            val id = nextCallTreeId++
            callTreeNodes.add(
                CallTreeNode(
                    id = id,
                    parentId = parentId,
                    functionName = functionName,
                    argsSummary = argsSummary,
                    callLine = callLine,
                    depth = depth,
                    isActive = true,
                    isCompleted = false
                )
            )
            activeCallTreeStack.add(id)
            return id
        }

        private fun popCallTreeNode(nodeId: Int, returnValue: String?) {
            activeCallTreeStack.remove(nodeId)
            val idx = callTreeNodes.indexOfFirst { it.id == nodeId }
            if (idx >= 0) {
                callTreeNodes[idx] = callTreeNodes[idx].copy(
                    isActive = false,
                    isCompleted = true,
                    returnValue = returnValue
                )
            }
            val newActiveId = activeCallTreeStack.lastOrNull()
            if (newActiveId != null) {
                val pIdx = callTreeNodes.indexOfFirst { it.id == newActiveId }
                if (pIdx >= 0) {
                    callTreeNodes[pIdx] = callTreeNodes[pIdx].copy(isActive = true)
                }
            }
        }

        private fun recordConstantActor(valueText: String, typeName: String, line: Int): ActorTokenRef {
            // Deactivate older constants from earlier lines, keep recent distinct constants visible
            for (i in recentConstants.indices) {
                if (recentConstants[i].line != line) {
                    recentConstants[i] = recentConstants[i].copy(isActive = false)
                }
            }
            val existingIdx = recentConstants.indexOfLast { it.valueText == valueText && it.typeName == typeName }
            val actor = if (existingIdx >= 0) {
                val updated = recentConstants[existingIdx].copy(line = line, isActive = true)
                recentConstants[existingIdx] = updated
                updated
            } else {
                val created = ConstantActor(
                    nodeId = "const:${nextConstId++}",
                    valueText = valueText,
                    typeName = typeName,
                    line = line,
                    isActive = true
                )
                recentConstants.add(created)
                if (recentConstants.size > 8) {
                    recentConstants.removeAt(0)
                }
                created
            }
            val ref = ActorTokenRef(
                nodeId = actor.nodeId,
                quadrant = TheaterQuadrant.CONSTANT_AREA,
                label = actor.typeName,
                valueText = actor.valueText
            )
            evalSourceRefs.add(ref)
            if (evalSourceRefs.size > 6) evalSourceRefs.removeAt(0)
            return ref
        }

        private fun recordVarSource(mv: MutableVar) {
            val quad = if (mv.role == VariableRole.GLOBAL || mv.role == VariableRole.STATIC_FIELD) {
                TheaterQuadrant.CONSTANT_AREA
            } else {
                TheaterQuadrant.METHOD_AREA
            }
            evalSourceRefs.add(
                ActorTokenRef(
                    nodeId = mv.nodeId,
                    quadrant = quad,
                    label = mv.name,
                    valueText = formatDisplay(mv.resolvedValue())
                )
            )
            if (evalSourceRefs.size > 6) evalSourceRefs.removeAt(0)
        }

        fun run(): ExecutionTraceResult {
            try {
                // Initialize static class fields (Java static fields / Python class attrs)
                initStaticClassFields()

                when (program.language) {
                    CodeLanguage.PYTHON -> {
                        val rootLine = program.topLevelStmts.firstOrNull()?.line ?: 1
                        callStack.add(MutableFrame(nextFrameId++, "<module>", rootLine, depth = 0))
                        val rootTreeId = pushCallTreeNode("<module>", "", rootLine, depth = 0)
                        emit(
                            line = rootLine,
                            kind = StepKind.START,
                            eventType = ExecutionEventType.PROGRAM_STARTED,
                            narration = "Starting Python execution in <module> namespace"
                        )
                        executeBlock(program.topLevelStmts)
                        popCallTreeNode(rootTreeId, "None")
                    }

                    CodeLanguage.CPP, CodeLanguage.JAVA -> {
                        // Execute any C++ global variable declarations
                        if (program.language == CodeLanguage.CPP && program.topLevelStmts.isNotEmpty()) {
                            for (stmt in program.topLevelStmts) {
                                executeGlobalStmt(stmt)
                            }
                        }

                        val mainFn = findMainFunction()
                            ?: throw RuntimeEvalException(1, "Could not find entry point main(). Define main() to run.")
                        callStack.add(MutableFrame(nextFrameId++, "main()", mainFn.line, depth = 0))
                        val rootTreeId = pushCallTreeNode("main", "", mainFn.line, depth = 0)
                        emit(
                            line = mainFn.line,
                            kind = StepKind.START,
                            eventType = ExecutionEventType.STACK_FRAME_CREATED,
                            narration = "Created initial stack frame for ${program.language.displayName} main()",
                            isNewFrame = true
                        )
                        var mainReturn: String? = null
                        try {
                            executeBlock(mainFn.body)
                        } catch (ret: ReturnSignal) {
                            callStack.lastOrNull()?.returnValue = ret.value
                            mainReturn = formatDisplay(ret.value)
                        } finally {
                            callStack.lastOrNull()?.let { releaseCppStackObjects(it, mainFn.line) }
                            popCallTreeNode(rootTreeId, mainReturn)
                        }
                    }
                }

                val lastLine = snapshots.lastOrNull()?.line ?: 1
                emit(
                    line = lastLine,
                    kind = StepKind.FINISHED,
                    eventType = ExecutionEventType.PROGRAM_FINISHED,
                    narration = "Program execution finished cleanly"
                )
                return ExecutionTraceResult(snapshots = snapshots, events = events, completed = true)
            } catch (needInput: NeedInputSignal) {
                return ExecutionTraceResult(
                    snapshots = snapshots,
                    events = events,
                    awaitingInputPrompt = needInput.prompt,
                    completed = false
                )
            } catch (thrown: ThrownExceptionSignal) {
                val msg = "Uncaught ${thrown.typeName}: ${thrown.message}"
                consoleEntries.add(ConsoleEntry(nextConsoleId++, msg, ConsoleEntryType.ERROR))
                emit(
                    line = thrown.line,
                    kind = StepKind.ERROR,
                    eventType = ExecutionEventType.EXCEPTION_RAISED,
                    narration = msg,
                    errorMessage = msg
                )
                return ExecutionTraceResult(snapshots = snapshots, events = events, errorMessage = msg, completed = false)
            } catch (err: RuntimeEvalException) {
                consoleEntries.add(
                    ConsoleEntry(nextConsoleId++, "RuntimeError (line ${err.line}): ${err.message}", ConsoleEntryType.ERROR)
                )
                emit(
                    line = err.line,
                    kind = StepKind.ERROR,
                    eventType = ExecutionEventType.EXCEPTION_RAISED,
                    narration = err.message,
                    errorMessage = err.message
                )
                return ExecutionTraceResult(
                    snapshots = snapshots,
                    events = events,
                    errorMessage = err.message,
                    completed = false
                )
            }
        }

        private fun initStaticClassFields() {
            for (cls in program.classes) {
                val staticFields = cls.fields.filter { it.isStatic }
                if (staticFields.isEmpty()) continue
                val map = staticClassFields.getOrPut(cls.name) { LinkedHashMap() }
                for (f in staticFields) {
                    val value = f.initializer?.let { evalExpr(it) } ?: defaultValueForType(f.typeName)
                    val addr = if (program.language == CodeLanguage.CPP) allocateStackAddress() else null
                    map[f.name] = MutableVar(
                        nodeId = "static:${cls.name}.${f.name}",
                        name = f.name,
                        typeName = f.typeName ?: value.typeLabel(),
                        value = value,
                        memoryAddress = addr,
                        role = VariableRole.STATIC_FIELD,
                        bindingKind = bindingKindFor(value, isPtr = false, isRef = false)
                    )
                }
            }
        }

        private fun executeGlobalStmt(stmt: Stmt) {
            when (stmt) {
                is MultiStmt -> stmt.stmts.forEach { executeGlobalStmt(it) }
                is VarDeclStmt -> {
                    val v = stmt.initializer?.let { evalExpr(it) } ?: defaultValueForType(stmt.typeName)
                    val addr = allocateStackAddress()
                    val mv = MutableVar(
                        nodeId = "global:${stmt.name}",
                        name = stmt.name,
                        typeName = stmt.typeName ?: v.typeLabel(),
                        value = v,
                        memoryAddress = addr,
                        role = VariableRole.GLOBAL,
                        bindingKind = bindingKindFor(v, stmt.isPointer, stmt.isReference)
                    )
                    globalVars[stmt.name] = mv
                    emit(
                        line = stmt.line,
                        kind = StepKind.VARIABLE,
                        eventType = ExecutionEventType.VARIABLE_CREATED,
                        narration = "Initialized global ${stmt.name} = ${formatDisplay(v)}",
                        highlightNodeId = mv.nodeId,
                        justCreatedNodeId = mv.nodeId
                    )
                }
                else -> {}
            }
        }

        private fun findMainFunction(): FuncDecl? {
            program.functions.firstOrNull { it.name == "main" && it.body.isNotEmpty() }?.let { return it }
            for (cls in program.classes) {
                cls.methods.firstOrNull { it.name == "main" && it.body.isNotEmpty() }?.let { return it }
            }
            return null
        }

        private fun executeBlock(stmts: List<Stmt>) {
            for (stmt in stmts) {
                executeStmt(stmt)
            }
        }

        private fun executeStmt(stmt: Stmt) {
            when (stmt) {
                is MultiStmt -> stmt.stmts.forEach { executeStmt(it) }

                is GlobalDeclStmt -> {
                    callStack.lastOrNull()?.globalNames?.addAll(stmt.names)
                }

                is VarDeclStmt -> executeVarDecl(stmt)

                is AssignStmt -> executeAssign(stmt)

                is TupleUnpackAssignStmt -> {
                    // Evaluate all RHS values first (true Python swap semantics!)
                    val evaluated = stmt.values.map { evalExpr(it) }
                    stmt.targets.forEachIndexed { i, target ->
                        val rhs = evaluated.getOrElse(i) { NullVal }
                        when (target) {
                            is VarExpr -> assignVariableByName(target.name, "=", rhs, stmt.line, target.pretty())
                            is IndexExpr -> assignToIndex(target.target, target.index, "=", rhs, stmt.line)
                            is FieldAccessExpr -> assignToField(target.target, target.field, "=", rhs, stmt.line)
                            else -> throw RuntimeEvalException(stmt.line, "Invalid unpacking target")
                        }
                    }
                }

                is DerefAssignStmt -> {
                    val ptrVal = evalExpr(stmt.pointerExpr)
                    val ptr = ptrVal as? PointerVal
                        ?: throw RuntimeEvalException(stmt.line, "Cannot dereference non-pointer value ${formatDisplay(ptrVal)}")
                    val addr = ptr.targetAddress
                        ?: throw RuntimeEvalException(stmt.line, "Null pointer dereference on ${stmt.pointerExpr.pretty()}")
                    val rhs = evalExpr(stmt.value)

                    // Check if pointing to a stack/global variable address
                    val targetVar = findVarByAddress(addr)
                    if (targetVar != null) {
                        val prev = targetVar.value
                        val finalVal = if (stmt.operator == "=") rhs else {
                            applyBinaryOp(prev, stmt.operator.removeSuffix("="), rhs, stmt.line)
                        }
                        targetVar.previousValue = prev
                        targetVar.value = finalVal
                        emit(
                            line = stmt.line,
                            kind = StepKind.VARIABLE,
                            eventType = ExecutionEventType.VARIABLE_UPDATED,
                            narration = "Dereferenced *${stmt.pointerExpr.pretty()} ($addr): ${targetVar.name} changed ${formatDisplay(prev)} → ${formatDisplay(finalVal)}",
                            highlightNodeId = targetVar.nodeId,
                            justUpdatedNodeId = targetVar.nodeId,
                            expressionStage = ExpressionTheatreState(
                                expressionText = "*${stmt.pointerExpr.pretty()} ${stmt.operator} ${stmt.value.pretty()}",
                                resultText = formatDisplay(finalVal),
                                oldValueText = formatDisplay(prev),
                                targetName = "*${stmt.pointerExpr.pretty()} (${targetVar.name})",
                                badge = "DEREF SET"
                            )
                        )
                        return
                    }

                    // Otherwise check heap primitive box
                    val heapPrim = heap[addr] as? MutableHeapPrimitive
                    if (heapPrim != null) {
                        if (heapPrim.isDeallocated) throw RuntimeEvalException(stmt.line, "Use-after-free on $addr")
                        val prev = heapPrim.value
                        val finalVal = if (stmt.operator == "=") rhs else {
                            applyBinaryOp(prev, stmt.operator.removeSuffix("="), rhs, stmt.line)
                        }
                        heapPrim.previousValue = prev
                        heapPrim.value = finalVal
                        emit(
                            line = stmt.line,
                            kind = StepKind.HEAP,
                            eventType = ExecutionEventType.OBJECT_MUTATED,
                            narration = "Updated heap memory at $addr: ${formatDisplay(prev)} → ${formatDisplay(finalVal)}",
                            highlightHeapAddr = addr,
                            expressionStage = ExpressionTheatreState(
                                expressionText = "*${stmt.pointerExpr.pretty()} = ${formatDisplay(finalVal)}",
                                resultText = formatDisplay(finalVal),
                                oldValueText = formatDisplay(prev),
                                badge = "HEAP WRITE"
                            )
                        )
                        return
                    }
                    throw RuntimeEvalException(stmt.line, "Invalid memory address $addr")
                }

                is IndexAssignStmt -> {
                    val rhs = evalExpr(stmt.value)
                    assignToIndex(stmt.target, stmt.index, stmt.operator, rhs, stmt.line)
                }

                is FieldAssignStmt -> {
                    val rhs = evalExpr(stmt.value)
                    assignToField(stmt.target, stmt.field, stmt.operator, rhs, stmt.line)
                }

                is DeleteStmt -> {
                    val v = evalExpr(stmt.target)
                    val addr = when (v) {
                        is PointerVal -> v.targetAddress
                        is RefVal -> v.address
                        else -> null
                    } ?: throw RuntimeEvalException(stmt.line, "Cannot delete non-pointer ${formatDisplay(v)}")
                    val obj = heap[addr]
                        ?: throw RuntimeEvalException(stmt.line, "Address $addr is not a heap allocation")
                    obj.isDeallocated = true
                    emit(
                        line = stmt.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.MEMORY_RELEASED,
                        narration = "Released heap memory $addr (${obj.typeName}) via delete",
                        highlightHeapAddr = addr,
                        expressionStage = ExpressionTheatreState(
                            expressionText = "delete ${stmt.target.pretty()}",
                            resultText = "FREED $addr",
                            badge = "FREE"
                        )
                    )
                    heap.remove(addr)
                }

                is IfStmt -> {
                    val condVal = evalExpr(stmt.condition)
                    val truth = isTruthy(condVal)
                    emit(
                        line = stmt.line,
                        kind = StepKind.BRANCH,
                        eventType = ExecutionEventType.CONDITION_EVALUATED,
                        narration = "if (${stmt.condition.pretty()}) evaluated to ${if (truth) "TRUE → enter block" else "FALSE → skip"}",
                        expressionStage = ExpressionTheatreState(
                            expressionText = "if (${stmt.condition.pretty()})",
                            resultText = if (truth) "TRUE" else "FALSE",
                            badge = "CONDITION"
                        ),
                        controlFlow = ControlFlowState(
                            kind = "IF",
                            expression = stmt.condition.pretty(),
                            decisionLabel = if (truth) "TRUE → then branch" else if (stmt.elseBranch.isNotEmpty()) "FALSE → else branch" else "FALSE → skip",
                            branchTaken = truth
                        )
                    )
                    if (truth) {
                        executeBlock(stmt.thenBranch)
                    } else if (stmt.elseBranch.isNotEmpty()) {
                        executeBlock(stmt.elseBranch)
                    }
                }

                is SwitchStmt -> {
                    val subjectVal = unwrapValue(evalExpr(stmt.subject))
                    var matchedIdx = -1
                    var defaultIdx = -1
                    stmt.cases.forEachIndexed { idx, c ->
                        if (c.matchExpr == null) {
                            defaultIdx = idx
                        } else if (matchedIdx == -1) {
                            val caseVal = unwrapValue(evalExpr(c.matchExpr))
                            if (valuesEqual(subjectVal, caseVal)) {
                                matchedIdx = idx
                            }
                        }
                    }
                    val startIdx = if (matchedIdx != -1) matchedIdx else defaultIdx
                    val matchDesc = if (matchedIdx != -1) {
                        "Matched case ${stmt.cases[matchedIdx].matchExpr?.pretty()}"
                    } else if (defaultIdx != -1) {
                        "Matched default case"
                    } else {
                        "No case matched"
                    }
                    emit(
                        line = stmt.line,
                        kind = StepKind.BRANCH,
                        eventType = ExecutionEventType.CONDITION_EVALUATED,
                        narration = "switch (${stmt.subject.pretty()} = ${formatDisplay(subjectVal)}) → $matchDesc",
                        controlFlow = ControlFlowState(
                            kind = "SWITCH",
                            expression = "${stmt.subject.pretty()} == ${formatDisplay(subjectVal)}",
                            decisionLabel = matchDesc,
                            branchTaken = startIdx != -1
                        )
                    )
                    if (startIdx != -1) {
                        try {
                            for (i in startIdx..stmt.cases.lastIndex) {
                                executeBlock(stmt.cases[i].body)
                            }
                        } catch (_: BreakSignal) {
                            // Normal switch break
                        }
                    }
                }

                is WhileStmt -> {
                    var iter = 0
                    while (true) {
                        val condVal = evalExpr(stmt.condition)
                        val truth = isTruthy(condVal)
                        iter++
                        emit(
                            line = stmt.line,
                            kind = StepKind.BRANCH,
                            eventType = if (truth) ExecutionEventType.LOOP_ITERATION else ExecutionEventType.CONDITION_EVALUATED,
                            narration = "while (${stmt.condition.pretty()}) → ${if (truth) "TRUE (iteration #$iter)" else "FALSE → exit loop"}",
                            expressionStage = ExpressionTheatreState(
                                expressionText = "while (${stmt.condition.pretty()})",
                                resultText = if (truth) "TRUE (#$iter)" else "EXIT",
                                badge = "WHILE"
                            ),
                            controlFlow = ControlFlowState(
                                kind = "WHILE",
                                expression = stmt.condition.pretty(),
                                decisionLabel = if (truth) "Iteration #$iter" else "Condition false → exit",
                                branchTaken = truth,
                                iterationNumber = iter
                            )
                        )
                        if (!truth) break
                        try {
                            executeBlock(stmt.body)
                        } catch (_: BreakSignal) {
                            break
                        } catch (_: ContinueSignal) {
                            continue
                        }
                    }
                }

                is DoWhileStmt -> {
                    var iter = 0
                    while (true) {
                        iter++
                        emit(
                            line = stmt.line,
                            kind = StepKind.BRANCH,
                            eventType = ExecutionEventType.LOOP_ITERATION,
                            narration = "do-while body iteration #$iter",
                            controlFlow = ControlFlowState(
                                kind = "DO-WHILE",
                                expression = stmt.condition.pretty(),
                                decisionLabel = "Executing body (#$iter)",
                                branchTaken = true,
                                iterationNumber = iter
                            )
                        )
                        try {
                            executeBlock(stmt.body)
                        } catch (_: BreakSignal) {
                            break
                        } catch (_: ContinueSignal) {
                            // check condition
                        }
                        val condVal = evalExpr(stmt.condition)
                        val truth = isTruthy(condVal)
                        emit(
                            line = stmt.condition.line,
                            kind = StepKind.BRANCH,
                            eventType = ExecutionEventType.CONDITION_EVALUATED,
                            narration = "do-while check (${stmt.condition.pretty()}) → ${if (truth) "TRUE → repeat" else "FALSE → exit"}",
                            controlFlow = ControlFlowState(
                                kind = "DO-WHILE",
                                expression = stmt.condition.pretty(),
                                decisionLabel = if (truth) "TRUE → continue" else "FALSE → exit",
                                branchTaken = truth,
                                iterationNumber = iter
                            )
                        )
                        if (!truth) break
                    }
                }

                is ForRangeStmt -> {
                    val items = resolveIterable(stmt.iterable)
                    for ((idx, item) in items.withIndex()) {
                        val stored = if (program.language == CodeLanguage.PYTHON) ensurePyObject(item, stmt.line) else item
                        val mv = upsertFrameVar(stmt.varName, stored.typeLabel(), stored)
                        emit(
                            line = stmt.line,
                            kind = StepKind.BRANCH,
                            eventType = ExecutionEventType.LOOP_ITERATION,
                            narration = "for ${stmt.varName} = ${formatDisplay(stored)} (iteration ${idx + 1}/${items.size})",
                            highlightNodeId = mv.nodeId,
                            justUpdatedNodeId = mv.nodeId,
                            controlFlow = ControlFlowState(
                                kind = "FOR-IN",
                                expression = "${stmt.varName} in ${stmt.iterable.pretty()}",
                                decisionLabel = "${stmt.varName} = ${formatDisplay(stored)} (${idx + 1}/${items.size})",
                                branchTaken = true,
                                iterationNumber = idx + 1
                            )
                        )
                        try {
                            executeBlock(stmt.body)
                        } catch (_: BreakSignal) {
                            break
                        } catch (_: ContinueSignal) {
                            continue
                        }
                    }
                }

                is ForClassicStmt -> {
                    stmt.init?.let { executeStmt(it) }
                    var iter = 0
                    while (true) {
                        iter++
                        if (stmt.condition != null) {
                            val condVal = evalExpr(stmt.condition)
                            val truth = isTruthy(condVal)
                            emit(
                                line = stmt.line,
                                kind = StepKind.BRANCH,
                                eventType = if (truth) ExecutionEventType.LOOP_ITERATION else ExecutionEventType.CONDITION_EVALUATED,
                                narration = "for (${stmt.condition.pretty()}) → ${if (truth) "TRUE (iteration #$iter)" else "FALSE → exit"}",
                                expressionStage = ExpressionTheatreState(
                                    expressionText = stmt.condition.pretty(),
                                    resultText = if (truth) "TRUE (#$iter)" else "EXIT",
                                    badge = "FOR"
                                ),
                                controlFlow = ControlFlowState(
                                    kind = "FOR",
                                    expression = stmt.condition.pretty(),
                                    decisionLabel = if (truth) "Iteration #$iter" else "Exit loop",
                                    branchTaken = truth,
                                    iterationNumber = iter
                                )
                            )
                            if (!truth) break
                        }
                        try {
                            executeBlock(stmt.body)
                        } catch (_: BreakSignal) {
                            break
                        } catch (_: ContinueSignal) {
                            // fall through to update
                        }
                        stmt.update?.let { executeStmt(it) }
                    }
                }

                is TryCatchStmt -> {
                    try {
                        executeBlock(stmt.tryBody)
                    } catch (ex: ThrownExceptionSignal) {
                        if (stmt.catchBody.isNotEmpty()) {
                            if (stmt.catchVarName != null) {
                                val exVal = if (program.language == CodeLanguage.PYTHON) {
                                    ensurePyObject(StringVal("${ex.typeName}: ${ex.message}"), stmt.line)
                                } else {
                                    StringVal("${ex.typeName}: ${ex.message}")
                                }
                                upsertFrameVar(stmt.catchVarName, stmt.catchTypeName ?: "Exception", exVal)
                            }
                            emit(
                                line = stmt.line,
                                kind = StepKind.BRANCH,
                                eventType = ExecutionEventType.EXCEPTION_RAISED,
                                narration = "Caught ${ex.typeName}: ${ex.message}",
                                controlFlow = ControlFlowState(
                                    kind = "CATCH",
                                    expression = ex.typeName,
                                    decisionLabel = "Caught: ${ex.message}",
                                    branchTaken = true
                                )
                            )
                            executeBlock(stmt.catchBody)
                        } else {
                            throw ex
                        }
                    } finally {
                        if (stmt.finallyBody.isNotEmpty()) {
                            executeBlock(stmt.finallyBody)
                        }
                    }
                }

                is ThrowStmt -> {
                    val v = stmt.expr?.let { evalExpr(it) }
                    val msg = v?.let { formatForPrint(it) } ?: "Exception"
                    val exType = if (stmt.expr is CallExpr) stmt.expr.callee else "Exception"
                    emit(
                        line = stmt.line,
                        kind = StepKind.ERROR,
                        eventType = ExecutionEventType.EXCEPTION_RAISED,
                        narration = "Raised $exType($msg)"
                    )
                    throw ThrownExceptionSignal(exType, msg, stmt.line)
                }

                is ReturnStmt -> {
                    val retVal = stmt.value?.let { evalExpr(it) } ?: NullVal
                    val frame = callStack.lastOrNull()
                    frame?.returnValue = retVal
                    emit(
                        line = stmt.line,
                        kind = StepKind.RETURN,
                        eventType = ExecutionEventType.FUNCTION_EXITED,
                        narration = "Returning ${formatDisplay(retVal)} from ${frame?.functionName.orEmpty()}",
                        expressionStage = ExpressionTheatreState(
                            expressionText = "return ${stmt.value?.pretty().orEmpty()}",
                            resultText = formatDisplay(retVal),
                            badge = "RETURN"
                        ),
                        controlFlow = ControlFlowState(
                            kind = "RETURN",
                            expression = frame?.functionName.orEmpty(),
                            decisionLabel = "Return ${formatDisplay(retVal)}"
                        ),
                        isReturningFrame = true
                    )
                    throw ReturnSignal(retVal)
                }

                is PrintStmt -> {
                    val renderedParts = stmt.args.map { formatForPrint(evalExpr(it)) }
                    val text = renderedParts.joinToString(stmt.separator)
                    consoleEntries.add(
                        ConsoleEntry(
                            id = nextConsoleId++,
                            text = text,
                            type = ConsoleEntryType.STDOUT,
                            appendNewline = stmt.appendNewline
                        )
                    )
                    emit(
                        line = stmt.line,
                        kind = StepKind.OUTPUT,
                        eventType = ExecutionEventType.OUTPUT_GENERATED,
                        narration = "Output generated: $text",
                        expressionStage = ExpressionTheatreState(
                            expressionText = "output",
                            resultText = text,
                            badge = "STDOUT"
                        )
                    )
                }

                is CinStmt -> {
                    for (targetExpr in stmt.targets) {
                        val targetLabel = targetExpr.pretty()
                        val existingVar = (targetExpr as? VarExpr)?.let { findVar(it.name) }
                        val resolvedType = resolveCinTargetType(targetExpr)
                        val mode = if (stmt.isLineRead) {
                            InputParseMode.STRING
                        } else {
                            parseModeForCppType(resolvedType)
                        }
                        val readVal = readInteractiveInput("cin >> $targetLabel", mode, stmt.line)
                        val coercedVal = coerceCinValue(readVal, resolvedType)

                        when (targetExpr) {
                            is VarExpr -> {
                                if (existingVar != null && existingVar.aliasTarget != null) {
                                    assignVariableByName(targetExpr.name, "=", coercedVal, stmt.line, "cin")
                                } else {
                                    val mv = upsertFrameVar(targetExpr.name, existingVar?.typeName ?: coercedVal.typeLabel(), coercedVal)
                                    emit(
                                        line = stmt.line,
                                        kind = StepKind.INPUT_RECEIVED,
                                        eventType = ExecutionEventType.INPUT_RECEIVED,
                                        narration = "Read $targetLabel ← ${formatDisplay(coercedVal)} from console",
                                        highlightNodeId = mv.nodeId,
                                        justUpdatedNodeId = mv.nodeId,
                                        expressionStage = ExpressionTheatreState(
                                            expressionText = "cin >> $targetLabel",
                                            resultText = formatDisplay(coercedVal),
                                            targetName = targetLabel,
                                            badge = "STDIN"
                                        )
                                    )
                                }
                            }
                            is IndexExpr -> assignToIndex(targetExpr.target, targetExpr.index, "=", coercedVal, stmt.line)
                            is FieldAccessExpr -> assignToField(targetExpr.target, targetExpr.field, "=", coercedVal, stmt.line)
                            is DerefExpr -> {
                                val ptrVal = evalExpr(targetExpr.pointerExpr)
                                val ptr = ptrVal as? PointerVal
                                    ?: throw RuntimeEvalException(stmt.line, "Cannot dereference ${formatDisplay(ptrVal)}")
                                val addr = ptr.targetAddress
                                    ?: throw RuntimeEvalException(stmt.line, "Null pointer dereference on $targetLabel")
                                val pointedVar = findVarByAddress(addr)
                                if (pointedVar != null) {
                                    pointedVar.previousValue = pointedVar.value
                                    pointedVar.value = coercedVal
                                    emit(
                                        line = stmt.line,
                                        kind = StepKind.INPUT_RECEIVED,
                                        eventType = ExecutionEventType.INPUT_RECEIVED,
                                        narration = "Read $targetLabel (${pointedVar.name}) ← ${formatDisplay(coercedVal)}",
                                        highlightNodeId = pointedVar.nodeId,
                                        justUpdatedNodeId = pointedVar.nodeId,
                                        expressionStage = ExpressionTheatreState(
                                            expressionText = "cin >> $targetLabel",
                                            resultText = formatDisplay(coercedVal),
                                            targetName = pointedVar.name,
                                            badge = "STDIN"
                                        )
                                    )
                                } else {
                                    val primObj = heap[addr] as? MutableHeapPrimitive
                                        ?: throw RuntimeEvalException(stmt.line, "Invalid pointer target $addr")
                                    primObj.previousValue = primObj.value
                                    primObj.value = coercedVal
                                    emit(
                                        line = stmt.line,
                                        kind = StepKind.INPUT_RECEIVED,
                                        eventType = ExecutionEventType.INPUT_RECEIVED,
                                        narration = "Read $targetLabel (heap $addr) ← ${formatDisplay(coercedVal)}",
                                        highlightHeapAddr = addr,
                                        expressionStage = ExpressionTheatreState(
                                            expressionText = "cin >> $targetLabel",
                                            resultText = formatDisplay(coercedVal),
                                            targetName = addr,
                                            badge = "STDIN"
                                        )
                                    )
                                }
                            }
                            else -> throw RuntimeEvalException(stmt.line, "Invalid cin target: $targetLabel")
                        }
                    }
                }

                is ExprStmt -> {
                    if (stmt.expr !is NullLit) {
                        val res = evalExpr(stmt.expr)
                        if (stmt.expr is PostfixExpr) {
                            val mv = findVar(stmt.expr.name)
                            emit(
                                line = stmt.line,
                                kind = StepKind.VARIABLE,
                                eventType = ExecutionEventType.VARIABLE_UPDATED,
                                narration = "Updated ${stmt.expr.name} via ${stmt.expr.op} → ${formatDisplay(res)}",
                                highlightNodeId = mv?.nodeId,
                                justUpdatedNodeId = mv?.nodeId,
                                expressionStage = ExpressionTheatreState(
                                    expressionText = stmt.expr.pretty(),
                                    resultText = formatDisplay(res),
                                    oldValueText = mv?.previousValue?.let { formatDisplay(it) },
                                    targetName = stmt.expr.name,
                                    badge = "UPDATE"
                                )
                            )
                        }
                    }
                }

                is BreakStmt -> throw BreakSignal()
                is ContinueStmt -> throw ContinueSignal()
            }
        }

        private fun executeVarDecl(stmt: VarDeclStmt) {
            val frame = callStack.lastOrNull() ?: return

            // C++ Reference variable: int& r = x;
            if (program.language == CodeLanguage.CPP && stmt.isReference && stmt.initializer is VarExpr) {
                val targetVar = findVar(stmt.initializer.name)
                    ?: throw RuntimeEvalException(stmt.line, "Undefined variable '${stmt.initializer.name}' for reference")
                val mv = MutableVar(
                    nodeId = "f${frame.id}:${stmt.name}",
                    name = stmt.name,
                    typeName = stmt.typeName ?: "${targetVar.typeName}&",
                    value = targetVar.resolvedValue(),
                    memoryAddress = targetVar.resolvedAddress(),
                    role = VariableRole.LOCAL,
                    bindingKind = BindingKind.CPP_REFERENCE_ALIAS,
                    aliasTarget = targetVar
                )
                frame.vars[stmt.name] = mv
                emit(
                    line = stmt.line,
                    kind = StepKind.VARIABLE,
                    eventType = ExecutionEventType.REFERENCE_CREATED,
                    narration = "Bound C++ reference ${stmt.name} (&) as alias to ${targetVar.name} (${targetVar.resolvedAddress()})",
                    highlightNodeId = mv.nodeId,
                    justCreatedNodeId = mv.nodeId,
                    expressionStage = ExpressionTheatreState(
                        expressionText = "${stmt.typeName} ${stmt.name} = ${targetVar.name}",
                        resultText = "alias → ${targetVar.name}",
                        badge = "REF &"
                    )
                )
                return
            }

            val evalRaw = if (stmt.initializer != null) {
                evalExpr(stmt.initializer)
            } else {
                defaultValueForType(stmt.typeName)
            }
            val rawVal = if (stmt.typeName == "char" && evalRaw is StringVal && evalRaw.value.length == 1) {
                CharVal(evalRaw.value[0])
            } else {
                evalRaw
            }

            // Track C++ stack-allocated objects for scope destruction
            if (program.language == CodeLanguage.CPP && rawVal is RefVal) {
                val obj = heap[rawVal.address]
                if (obj != null && obj.region == MemoryRegion.STACK_OBJECT) {
                    frame.stackOwnedObjects.add(rawVal.address)
                }
            }

            val addr = if (program.language == CodeLanguage.CPP) allocateStackAddress() else null
            val bKind = bindingKindFor(rawVal, stmt.isPointer, stmt.isReference)
            val mv = MutableVar(
                nodeId = "f${frame.id}:${stmt.name}",
                name = stmt.name,
                typeName = stmt.typeName ?: rawVal.typeLabel(),
                value = rawVal,
                memoryAddress = addr,
                role = VariableRole.LOCAL,
                bindingKind = bKind
            )
            frame.vars[stmt.name] = mv

            val evtType = when {
                stmt.isPointer || rawVal is PointerVal -> ExecutionEventType.POINTER_UPDATED
                rawVal is RefVal -> ExecutionEventType.REFERENCE_CREATED
                else -> ExecutionEventType.VARIABLE_CREATED
            }
            emit(
                line = stmt.line,
                kind = StepKind.VARIABLE,
                eventType = evtType,
                narration = "Created ${stmt.name} (${mv.typeName}) = ${formatDisplay(rawVal)}",
                highlightNodeId = mv.nodeId,
                justCreatedNodeId = mv.nodeId,
                expressionStage = ExpressionTheatreState(
                    expressionText = "${stmt.name} = ${stmt.initializer?.pretty() ?: formatDisplay(rawVal)}",
                    resultText = formatDisplay(rawVal),
                    targetName = stmt.name,
                    badge = if (stmt.isPointer) "PTR *" else "CREATE"
                )
            )
        }

        private fun executeAssign(stmt: AssignStmt) {
            val rhs = evalExpr(stmt.value)
            assignVariableByName(stmt.name, stmt.operator, rhs, stmt.line, stmt.value.pretty())
        }

        private fun assignVariableByName(
            name: String,
            operator: String,
            rhs: RuntimeValue,
            line: Int,
            rhsPretty: String
        ) {
            val frame = callStack.lastOrNull() ?: return
            val existing = if (name in frame.globalNames && callStack.isNotEmpty()) {
                callStack.first().vars[name]
            } else {
                frame.vars[name] ?: globalVars[name]
            }

            // Compute final value (compound assignment vs plain =)
            val computed: RuntimeValue = if (operator == "=") {
                rhs
            } else {
                val cur = existing?.resolvedValue()
                    ?: throw RuntimeEvalException(line, "Undefined variable '$name'")
                val op = operator.removeSuffix("=")
                val combined = applyBinaryOp(cur, op, rhs, line)
                emit(
                    line = line,
                    kind = StepKind.EXPRESSION,
                    eventType = ExecutionEventType.EXPRESSION_EVALUATED,
                    narration = "Evaluated $name $op ${formatDisplay(rhs)} → ${formatDisplay(combined)}",
                    expressionStage = ExpressionTheatreState(
                        expressionText = "$name $operator $rhsPretty",
                        leftOperand = formatDisplay(cur),
                        operator = op,
                        rightOperand = formatDisplay(rhs),
                        resultText = formatDisplay(combined),
                        badge = "CALC"
                    )
                )
                combined
            }

            // Python: ensure every bound value is an object in Python Object Space
            val storedVal = if (program.language == CodeLanguage.PYTHON) {
                ensurePyObject(computed, line)
            } else {
                computed
            }

            // If modifying a C++ reference alias, update the aliased target directly!
            if (existing != null && existing.aliasTarget != null) {
                val target = existing.aliasTarget!!
                val prev = target.value
                target.previousValue = prev
                target.value = storedVal
                existing.previousValue = prev
                existing.value = storedVal
                emit(
                    line = line,
                    kind = StepKind.VARIABLE,
                    eventType = ExecutionEventType.VARIABLE_UPDATED,
                    narration = "Updated reference $name (alias of ${target.name}): ${formatDisplay(prev)} → ${formatDisplay(storedVal)}",
                    highlightNodeId = target.nodeId,
                    justUpdatedNodeId = target.nodeId,
                    expressionStage = ExpressionTheatreState(
                        expressionText = "$name = $rhsPretty",
                        resultText = formatDisplay(storedVal),
                        oldValueText = formatDisplay(prev),
                        targetName = "$name → ${target.name}",
                        badge = "REF SET"
                    )
                )
                return
            }

            // Target frame (respect Python `global`)
            val targetMap = when {
                name in frame.globalNames && callStack.isNotEmpty() -> callStack.first().vars
                existing != null && globalVars.containsKey(name) && !frame.vars.containsKey(name) -> globalVars
                else -> frame.vars
            }
            val targetFrameId = if (name in frame.globalNames) callStack.first().id else frame.id

            val prevVal = existing?.value
            val isNew = existing == null
            val mv = if (existing != null) {
                existing.previousValue = prevVal
                existing.value = storedVal
                existing.bindingKind = bindingKindFor(storedVal, existing.bindingKind == BindingKind.CPP_POINTER, false)
                existing
            } else {
                val addr = if (program.language == CodeLanguage.CPP) allocateStackAddress() else null
                val created = MutableVar(
                    nodeId = "f$targetFrameId:$name",
                    name = name,
                    typeName = if (program.language == CodeLanguage.PYTHON) "name" else storedVal.typeLabel(),
                    value = storedVal,
                    memoryAddress = addr,
                    role = if (targetFrameId == 1 && program.language == CodeLanguage.PYTHON) VariableRole.GLOBAL else VariableRole.LOCAL,
                    bindingKind = bindingKindFor(storedVal, false, false)
                )
                targetMap[name] = created
                created
            }

            val isPythonRebind = program.language == CodeLanguage.PYTHON && !isNew && prevVal is RefVal && storedVal is RefVal && prevVal.address != storedVal.address
            val evtType = when {
                isNew && storedVal is RefVal -> ExecutionEventType.REFERENCE_CREATED
                isNew -> ExecutionEventType.VARIABLE_CREATED
                storedVal is PointerVal -> ExecutionEventType.POINTER_UPDATED
                else -> ExecutionEventType.VARIABLE_UPDATED
            }

            val narration = when {
                isPythonRebind -> "Rebound name '$name': ${prevVal?.display()} → ${storedVal.display()} (${formatDisplay(storedVal)})"
                isNew && program.language == CodeLanguage.PYTHON -> "Bound '$name' → ${storedVal.display()} (${formatDisplay(storedVal)})"
                isNew -> "Created $name = ${formatDisplay(storedVal)}"
                else -> "Updated $name: ${prevVal?.let { formatDisplay(it) } ?: ""} → ${formatDisplay(storedVal)}"
            }

            emit(
                line = line,
                kind = StepKind.VARIABLE,
                eventType = evtType,
                narration = narration,
                highlightNodeId = mv.nodeId,
                justCreatedNodeId = if (isNew) mv.nodeId else null,
                justUpdatedNodeId = if (!isNew) mv.nodeId else null,
                highlightHeapAddr = (storedVal as? RefVal)?.address,
                expressionStage = ExpressionTheatreState(
                    expressionText = "$name $operator $rhsPretty",
                    resultText = formatDisplay(storedVal),
                    oldValueText = prevVal?.let { formatDisplay(it) },
                    targetName = name,
                    badge = if (isPythonRebind) "REBIND" else if (isNew) "BIND" else "ASSIGN"
                )
            )
        }

        private fun assignToIndex(targetExpr: Expr, indexExpr: Expr, operator: String, rhs: RuntimeValue, line: Int) {
            val targetVal = evalExpr(targetExpr)
            val idxVal = unwrapValue(evalExpr(indexExpr))
            val ref = targetVal as? RefVal
                ?: throw RuntimeEvalException(line, "Cannot index into ${formatDisplay(targetVal)}")
            val obj = heap[ref.address]

            when (obj) {
                is MutableHeapArray -> {
                    if (obj.mutability == MutabilityKind.IMMUTABLE) {
                        throw ThrownExceptionSignal("TypeError", "'${obj.typeName}' object does not support item assignment", line)
                    }
                    val idx = asInt(idxVal, line).toInt()
                    if (idx < 0 || idx >= obj.elements.size) {
                        throw ThrownExceptionSignal("IndexError", "Index $idx out of bounds (length ${obj.elements.size})", line)
                    }
                    val prev = obj.elements[idx]
                    val finalVal = if (operator == "=") rhs else {
                        applyBinaryOp(prev, operator.removeSuffix("="), rhs, line)
                    }
                    obj.elements[idx] = finalVal
                    emit(
                        line = line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.ARRAY_ELEMENT_UPDATED,
                        narration = "Updated ${targetExpr.pretty()}[$idx]: ${formatDisplay(prev)} → ${formatDisplay(finalVal)}",
                        highlightHeapAddr = ref.address,
                        highlightHeapIdx = idx,
                        expressionStage = ExpressionTheatreState(
                            expressionText = "${targetExpr.pretty()}[$idx] = ${formatDisplay(finalVal)}",
                            resultText = formatDisplay(finalVal),
                            oldValueText = formatDisplay(prev),
                            targetName = "${targetExpr.pretty()}[$idx]",
                            badge = "ARRAY SET"
                        )
                    )
                }
                is MutableHeapDict -> {
                    val keyKey = formatForPrint(idxVal)
                    val prev = obj.entries[keyKey]?.second
                    val finalVal = if (operator == "=" || prev == null) rhs else {
                        applyBinaryOp(prev, operator.removeSuffix("="), rhs, line)
                    }
                    obj.entries[keyKey] = Pair(idxVal, finalVal)
                    emit(
                        line = line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_MUTATED,
                        narration = "Mutated dict ${ref.address}[${idxVal.display()}] ← ${formatDisplay(finalVal)}",
                        highlightHeapAddr = ref.address,
                        highlightHeapField = keyKey,
                        expressionStage = ExpressionTheatreState(
                            expressionText = "${targetExpr.pretty()}[${idxVal.display()}] = ${formatDisplay(finalVal)}",
                            resultText = formatDisplay(finalVal),
                            oldValueText = prev?.let { formatDisplay(it) },
                            badge = "DICT MUTATE"
                        )
                    )
                }
                else -> throw RuntimeEvalException(line, "Object at ${ref.address} is not subscriptable")
            }
        }

        private fun assignToField(targetExpr: Expr, field: String, operator: String, rhs: RuntimeValue, line: Int) {
            // Static class field assignment: Animal.count += 1
            if (targetExpr is VarExpr && staticClassFields.containsKey(targetExpr.name)) {
                val staticMap = staticClassFields[targetExpr.name]!!
                val mv = staticMap[field]
                    ?: throw RuntimeEvalException(line, "Static field '${targetExpr.name}.$field' not found")
                val prev = mv.value
                val finalVal = if (operator == "=") rhs else {
                    applyBinaryOp(prev, operator.removeSuffix("="), rhs, line)
                }
                mv.previousValue = prev
                mv.value = finalVal
                emit(
                    line = line,
                    kind = StepKind.VARIABLE,
                    eventType = ExecutionEventType.VARIABLE_UPDATED,
                    narration = "Updated static ${targetExpr.name}.$field: ${formatDisplay(prev)} → ${formatDisplay(finalVal)}",
                    highlightNodeId = mv.nodeId,
                    justUpdatedNodeId = mv.nodeId,
                    expressionStage = ExpressionTheatreState(
                        expressionText = "${targetExpr.name}.$field $operator ${formatDisplay(rhs)}",
                        resultText = formatDisplay(finalVal),
                        oldValueText = formatDisplay(prev),
                        targetName = "${targetExpr.name}.$field",
                        badge = "STATIC SET"
                    )
                )
                return
            }

            val targetVal = evalExpr(targetExpr)
            val ref = targetVal as? RefVal
                ?: throw RuntimeEvalException(line, "Cannot set field '$field' on ${formatDisplay(targetVal)}")
            val inst = heap[ref.address] as? MutableHeapInstance
                ?: throw RuntimeEvalException(line, "Object at ${ref.address} has no fields")
            val prev = inst.fields[field]
            val finalVal = if (operator == "=" || prev == null) rhs else {
                applyBinaryOp(prev, operator.removeSuffix("="), rhs, line)
            }
            inst.fields[field] = finalVal
            emit(
                line = line,
                kind = StepKind.HEAP,
                eventType = ExecutionEventType.OBJECT_MUTATED,
                narration = "Mutated ${inst.typeName}(${ref.address}).$field: ${prev?.let { formatDisplay(it) } ?: "unset"} → ${formatDisplay(finalVal)}",
                highlightHeapAddr = ref.address,
                highlightHeapField = field,
                prevFieldVal = prev?.let { formatDisplay(it) },
                expressionStage = ExpressionTheatreState(
                    expressionText = "${targetExpr.pretty()}.$field = ${formatDisplay(finalVal)}",
                    resultText = formatDisplay(finalVal),
                    oldValueText = prev?.let { formatDisplay(it) },
                    targetName = "${ref.address}.$field",
                    badge = "OBJ FIELD"
                )
            )
        }

        private fun resolveIterable(expr: Expr): List<RuntimeValue> {
            if (expr is CallExpr && expr.callee == "range") {
                val evaluated = expr.args.map { asInt(unwrapValue(evalExpr(it)), expr.line) }
                val (start, stop, step) = when (evaluated.size) {
                    1 -> Triple(0L, evaluated[0], 1L)
                    2 -> Triple(evaluated[0], evaluated[1], 1L)
                    3 -> Triple(evaluated[0], evaluated[1], evaluated[2])
                    else -> throw RuntimeEvalException(expr.line, "range() expects 1 to 3 arguments")
                }
                if (step == 0L) throw RuntimeEvalException(expr.line, "range() step cannot be 0")
                val list = mutableListOf<RuntimeValue>()
                var cur = start
                var guard = 0
                while ((step > 0 && cur < stop) || (step < 0 && cur > stop)) {
                    list.add(IntVal(cur))
                    cur += step
                    if (++guard > 500) break
                }
                return list
            }
            val valObj = evalExpr(expr)
            if (valObj is RefVal) {
                when (val obj = heap[valObj.address]) {
                    is MutableHeapArray -> return obj.elements.toList()
                    is MutableHeapSet -> return obj.elements.values.toList()
                    is MutableHeapDict -> return obj.entries.values.map { it.first }
                    is MutableHeapPrimitive -> {
                        val s = obj.value as? StringVal
                        if (s != null) return s.value.map { StringVal(it.toString()) }
                    }
                    else -> {}
                }
            }
            if (valObj is StringVal) return valObj.value.map { StringVal(it.toString()) }
            throw RuntimeEvalException(expr.line, "${expr.pretty()} is not iterable")
        }

        private fun evalExpr(expr: Expr): RuntimeValue {
            return when (expr) {
                is IntLit -> {
                    val v = IntVal(expr.value)
                    recordConstantActor(v.display(), "int", expr.line)
                    v
                }
                is DoubleLit -> {
                    val v = DoubleVal(expr.value)
                    recordConstantActor(v.display(), "double", expr.line)
                    v
                }
                is CharLit -> {
                    val v = CharVal(expr.value)
                    recordConstantActor(v.display(), "char", expr.line)
                    v
                }
                is BoolLit -> {
                    val v = BoolVal(expr.value)
                    recordConstantActor(v.display(), "bool", expr.line)
                    v
                }
                is NullLit -> {
                    recordConstantActor(if (program.language == CodeLanguage.PYTHON) "None" else "null", "null", expr.line)
                    NullVal
                }
                is StringLit -> {
                    val text = if (expr.isFString) interpolateFString(expr.value, expr.line) else expr.value
                    val v = StringVal(text)
                    recordConstantActor(v.display(), if (program.language == CodeLanguage.PYTHON) "str" else "string", expr.line)
                    v
                }
                is VarExpr -> {
                    val found = findVar(expr.name)
                    if (found != null) recordVarSource(found)
                    lookupVar(expr.name, expr.line)
                }

                is AddressOfExpr -> {
                    val mv = findVar(expr.targetName)
                        ?: throw RuntimeEvalException(expr.line, "Undefined variable '${expr.targetName}' for '&'")
                    val addr = mv.resolvedAddress() ?: allocateStackAddress()
                    val ptr = PointerVal(addr, mv.typeName, mv.name)
                    emitExprEval(expr, null, "&", mv.name, addr, "ADDR-OF")
                    ptr
                }

                is DerefExpr -> {
                    val ptrVal = evalExpr(expr.pointerExpr)
                    val ptr = ptrVal as? PointerVal
                        ?: throw RuntimeEvalException(expr.line, "Cannot dereference ${formatDisplay(ptrVal)}")
                    val addr = ptr.targetAddress
                        ?: throw RuntimeEvalException(expr.line, "Null pointer dereference on ${expr.pointerExpr.pretty()}")
                    val targetVar = findVarByAddress(addr)
                    if (targetVar != null) {
                        val v = targetVar.resolvedValue()
                        emitExprEval(expr, null, "*", addr, formatDisplay(v), "DEREF")
                        return v
                    }
                    val heapPrim = heap[addr] as? MutableHeapPrimitive
                    if (heapPrim != null) {
                        if (heapPrim.isDeallocated) throw RuntimeEvalException(expr.line, "Use-after-free on $addr")
                        emitExprEval(expr, null, "*", addr, formatDisplay(heapPrim.value), "DEREF")
                        return heapPrim.value
                    }
                    throw RuntimeEvalException(expr.line, "Cannot dereference address $addr")
                }

                is CastExpr -> {
                    val v = unwrapValue(evalExpr(expr.operand))
                    when (expr.targetType) {
                        "int", "long", "short", "byte" -> IntVal(asInt(v, expr.line))
                        "double", "float" -> DoubleVal(asDouble(v, expr.line))
                        "char" -> CharVal(asInt(v, expr.line).toInt().toChar())
                        "bool", "boolean" -> BoolVal(isTruthy(v))
                        else -> v
                    }
                }

                is TernaryExpr -> {
                    val cond = isTruthy(evalExpr(expr.condition))
                    if (cond) evalExpr(expr.thenExpr) else evalExpr(expr.elseExpr)
                }

                is UnaryExpr -> {
                    if (expr.op == "++" || expr.op == "--") {
                        val vExpr = expr.operand as? VarExpr
                            ?: throw RuntimeEvalException(expr.line, "Invalid target for ${expr.op}")
                        val mv = findVar(vExpr.name) ?: throw RuntimeEvalException(expr.line, "Undefined '${vExpr.name}'")
                        val cur = mv.resolvedValue()
                        val delta = if (expr.op == "++") 1L else -1L
                        val updated = applyBinaryOp(cur, "+", IntVal(delta), expr.line)
                        mv.previousValue = cur
                        mv.value = updated
                        mv.aliasTarget?.let { it.previousValue = cur; it.value = updated }
                        return updated
                    }
                    val inner = unwrapValue(evalExpr(expr.operand))
                    when (expr.op) {
                        "-" -> when (inner) {
                            is IntVal -> IntVal(-inner.value)
                            is DoubleVal -> DoubleVal(-inner.value)
                            else -> throw RuntimeEvalException(expr.line, "Cannot negate ${inner.display()}")
                        }
                        "+" -> inner
                        "!", "not" -> BoolVal(!isTruthy(inner))
                        else -> throw RuntimeEvalException(expr.line, "Unsupported unary '${expr.op}'")
                    }
                }

                is PostfixExpr -> {
                    val mv = findVar(expr.name) ?: throw RuntimeEvalException(expr.line, "Undefined '${expr.name}'")
                    val cur = mv.resolvedValue()
                    val delta = if (expr.op == "++") 1L else -1L
                    val updated = applyBinaryOp(cur, "+", IntVal(delta), expr.line)
                    mv.previousValue = cur
                    mv.value = updated
                    mv.aliasTarget?.let { it.previousValue = cur; it.value = updated }
                    updated
                }

                is BinaryExpr -> evalBinaryExpr(expr)

                is ListLit -> {
                    val items = expr.elements.map { evalExpr(it) }.toMutableList()
                    val addr = allocateHeapAddress()
                    val label = when (program.language) {
                        CodeLanguage.PYTHON -> "list"
                        CodeLanguage.CPP -> "array"
                        CodeLanguage.JAVA -> "array"
                    }
                    val region = when (program.language) {
                        CodeLanguage.PYTHON -> MemoryRegion.PYTHON_OBJECT_SPACE
                        CodeLanguage.CPP -> MemoryRegion.STACK_OBJECT
                        CodeLanguage.JAVA -> MemoryRegion.HEAP
                    }
                    heap[addr] = MutableHeapArray(addr, label, items, MutabilityKind.MUTABLE, region)
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_CREATED,
                        narration = "Created $label at $addr (${items.size} items)",
                        highlightHeapAddr = addr,
                        expressionStage = ExpressionTheatreState(
                            expressionText = expr.pretty(),
                            resultText = addr,
                            badge = "ALLOC"
                        )
                    )
                    RefVal(addr, label)
                }

                is TupleLit -> {
                    val items = expr.elements.map { evalExpr(it) }.toMutableList()
                    val addr = allocateHeapAddress()
                    heap[addr] = MutableHeapArray(addr, "tuple", items, MutabilityKind.IMMUTABLE, MemoryRegion.PYTHON_OBJECT_SPACE)
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_CREATED,
                        narration = "Created immutable tuple at $addr (${items.size} items)",
                        highlightHeapAddr = addr
                    )
                    RefVal(addr, "tuple")
                }

                is DictLit -> {
                    val map = LinkedHashMap<String, Pair<RuntimeValue, RuntimeValue>>()
                    expr.entries.forEach { (kExpr, vExpr) ->
                        val k = unwrapValue(evalExpr(kExpr))
                        val v = evalExpr(vExpr)
                        map[formatForPrint(k)] = Pair(k, v)
                    }
                    val addr = allocateHeapAddress()
                    heap[addr] = MutableHeapDict(addr, map)
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_CREATED,
                        narration = "Created mutable dict at $addr (${map.size} entries)",
                        highlightHeapAddr = addr
                    )
                    RefVal(addr, "dict")
                }

                is SetLit -> {
                    val map = LinkedHashMap<String, RuntimeValue>()
                    expr.elements.forEach { e ->
                        val v = unwrapValue(evalExpr(e))
                        map[formatForPrint(v)] = v
                    }
                    val addr = allocateHeapAddress()
                    heap[addr] = MutableHeapSet(addr, map)
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_CREATED,
                        narration = "Created mutable set at $addr (${map.size} items)",
                        highlightHeapAddr = addr
                    )
                    RefVal(addr, "set")
                }

                is ListCompExpr -> {
                    val items = resolveIterable(expr.iterableExpr)
                    val out = mutableListOf<RuntimeValue>()
                    val frame = callStack.lastOrNull()
                    val savedVar = frame?.vars?.get(expr.varName)
                    for (item in items) {
                        upsertFrameVar(expr.varName, item.typeLabel(), item)
                        val keep = expr.filterExpr == null || isTruthy(evalExpr(expr.filterExpr))
                        if (keep) out.add(evalExpr(expr.elementExpr))
                    }
                    if (frame != null) {
                        if (savedVar != null) frame.vars[expr.varName] = savedVar
                        else frame.vars.remove(expr.varName)
                    }
                    val addr = allocateHeapAddress()
                    heap[addr] = MutableHeapArray(addr, "list", out, MutabilityKind.MUTABLE, MemoryRegion.PYTHON_OBJECT_SPACE)
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.OBJECT_CREATED,
                        narration = "List comprehension built $addr (${out.size} items)",
                        highlightHeapAddr = addr
                    )
                    RefVal(addr, "list")
                }

                is SliceExpr -> {
                    val target = evalExpr(expr.target)
                    val startIdx = expr.start?.let { asInt(unwrapValue(evalExpr(it)), expr.line).toInt() }
                    val endIdx = expr.end?.let { asInt(unwrapValue(evalExpr(it)), expr.line).toInt() }
                    when (val unwrapped = unwrapValue(target)) {
                        is StringVal -> {
                            val s = (startIdx ?: 0).coerceIn(0, unwrapped.value.length)
                            val e = (endIdx ?: unwrapped.value.length).coerceIn(s, unwrapped.value.length)
                            StringVal(unwrapped.value.substring(s, e))
                        }
                        is RefVal -> {
                            val arr = heap[unwrapped.address] as? MutableHeapArray
                                ?: throw RuntimeEvalException(expr.line, "Cannot slice ${unwrapped.typeName}")
                            val s = (startIdx ?: 0).coerceIn(0, arr.elements.size)
                            val e = (endIdx ?: arr.elements.size).coerceIn(s, arr.elements.size)
                            val sliced = arr.elements.subList(s, e).toMutableList()
                            val addr = allocateHeapAddress()
                            heap[addr] = MutableHeapArray(addr, arr.typeName, sliced, arr.mutability, arr.region)
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.OBJECT_CREATED,
                                narration = "Sliced ${expr.pretty()} → new ${arr.typeName} at $addr",
                                highlightHeapAddr = addr
                            )
                            RefVal(addr, arr.typeName)
                        }
                        else -> throw RuntimeEvalException(expr.line, "Cannot slice ${formatDisplay(target)}")
                    }
                }

                is NewArrayExpr -> {
                    val size1 = asInt(unwrapValue(evalExpr(expr.sizeExpr)), expr.line).toInt().coerceIn(0, 100)
                    val addr = allocateHeapAddress()
                    if (expr.secondSizeExpr != null) {
                        val size2 = asInt(unwrapValue(evalExpr(expr.secondSizeExpr)), expr.line).toInt().coerceIn(0, 100)
                        val rows = MutableList<RuntimeValue>(size1) {
                            val rowAddr = allocateHeapAddress()
                            val rowElems = MutableList(size2) { defaultValueForType(expr.elementType) }
                            heap[rowAddr] = MutableHeapArray(rowAddr, "${expr.elementType}[]", rowElems, MutabilityKind.MUTABLE, MemoryRegion.HEAP)
                            RefVal(rowAddr, "${expr.elementType}[]")
                        }
                        heap[addr] = MutableHeapArray(addr, "${expr.elementType}[][]", rows, MutabilityKind.MUTABLE, MemoryRegion.HEAP)
                    } else {
                        val elems = MutableList(size1) { defaultValueForType(expr.elementType) }
                        heap[addr] = MutableHeapArray(addr, "${expr.elementType}[]", elems, MutabilityKind.MUTABLE, MemoryRegion.HEAP)
                    }
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.MEMORY_ALLOCATED,
                        narration = "Allocated ${expr.pretty()} on Heap at $addr",
                        highlightHeapAddr = addr
                    )
                    RefVal(addr, "${expr.elementType}[]")
                }

                is NewPrimitiveExpr -> {
                    val initVal = expr.initExpr?.let { evalExpr(it) } ?: defaultValueForType(expr.typeName)
                    val addr = allocateHeapAddress()
                    heap[addr] = MutableHeapPrimitive(
                        address = addr,
                        typeName = expr.typeName,
                        value = initVal,
                        mutability = MutabilityKind.MUTABLE,
                        region = MemoryRegion.HEAP
                    )
                    emit(
                        line = expr.line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.MEMORY_ALLOCATED,
                        narration = "Dynamically allocated ${expr.typeName} (${formatDisplay(initVal)}) on Heap at $addr",
                        highlightHeapAddr = addr,
                        expressionStage = ExpressionTheatreState(
                            expressionText = expr.pretty(),
                            resultText = addr,
                            badge = "NEW HEAP"
                        )
                    )
                    PointerVal(addr, expr.typeName, "heap ${expr.typeName}")
                }

                is NewObjectExpr -> instantiateClass(expr.className, expr.args, expr.line, expr.isHeapAllocated)

                is IndexExpr -> {
                    val target = evalExpr(expr.target)
                    val idxVal = unwrapValue(evalExpr(expr.index))
                    when (val unwrapped = unwrapValue(target)) {
                        is RefVal -> {
                            when (val obj = heap[unwrapped.address]) {
                                is MutableHeapArray -> {
                                    val idx = asInt(idxVal, expr.line).toInt()
                                    if (idx < 0 || idx >= obj.elements.size) {
                                        throw ThrownExceptionSignal("IndexError", "Index $idx out of bounds (size ${obj.elements.size})", expr.line)
                                    }
                                    val elem = obj.elements[idx]
                                    emit(
                                        line = expr.line,
                                        kind = StepKind.EXPRESSION,
                                        eventType = ExecutionEventType.ARRAY_ELEMENT_ACCESSED,
                                        narration = "Accessed ${expr.target.pretty()}[$idx] → ${formatDisplay(elem)}",
                                        highlightHeapAddr = unwrapped.address,
                                        highlightHeapIdx = idx,
                                        expressionStage = ExpressionTheatreState(
                                            expressionText = "${expr.target.pretty()}[$idx]",
                                            resultText = formatDisplay(elem),
                                            badge = "INDEX"
                                        )
                                    )
                                    elem
                                }
                                is MutableHeapDict -> {
                                    val keyStr = formatForPrint(idxVal)
                                    val found = obj.entries[keyStr]?.second
                                        ?: throw ThrownExceptionSignal("KeyError", "Key '$keyStr' not found", expr.line)
                                    emit(
                                        line = expr.line,
                                        kind = StepKind.EXPRESSION,
                                        eventType = ExecutionEventType.ARRAY_ELEMENT_ACCESSED,
                                        narration = "Read dict[${idxVal.display()}] → ${formatDisplay(found)}",
                                        highlightHeapAddr = unwrapped.address,
                                        highlightHeapField = keyStr
                                    )
                                    found
                                }
                                else -> throw RuntimeEvalException(expr.line, "${unwrapped.address} is not indexable")
                            }
                        }
                        is StringVal -> {
                            val idx = asInt(idxVal, expr.line).toInt()
                            if (idx < 0 || idx >= unwrapped.value.length) {
                                throw ThrownExceptionSignal("IndexError", "String index $idx out of bounds", expr.line)
                            }
                            StringVal(unwrapped.value[idx].toString())
                        }
                        else -> throw RuntimeEvalException(expr.line, "Cannot index ${formatDisplay(target)}")
                    }
                }

                is FieldAccessExpr -> {
                    if (expr.target is VarExpr && expr.target.name == "System" && expr.field == "in") {
                        return StringVal("System.in")
                    }
                    // Java static class field access: Animal.count
                    if (expr.target is VarExpr && staticClassFields.containsKey(expr.target.name)) {
                        val mv = staticClassFields[expr.target.name]!![expr.field]
                            ?: throw RuntimeEvalException(expr.line, "Unknown static field ${expr.target.name}.${expr.field}")
                        return mv.value
                    }
                    val target = evalExpr(expr.target)
                    when (val unwrapped = unwrapValue(target)) {
                        is RefVal -> {
                            when (val obj = heap[unwrapped.address]) {
                                is MutableHeapArray -> {
                                    if (expr.field == "length" || expr.field == "size") {
                                        IntVal(obj.elements.size.toLong())
                                    } else {
                                        throw RuntimeEvalException(expr.line, "Unknown array property '${expr.field}'")
                                    }
                                }
                                is MutableHeapInstance -> {
                                    val fieldVal = obj.fields[expr.field]
                                        ?: throw RuntimeEvalException(expr.line, "Unknown field '${expr.field}' on ${obj.typeName}")
                                    emit(
                                        line = expr.line,
                                        kind = StepKind.EXPRESSION,
                                        eventType = ExecutionEventType.EXPRESSION_EVALUATED,
                                        narration = "Read ${obj.typeName}(${unwrapped.address}).${expr.field} → ${formatDisplay(fieldVal)}",
                                        highlightHeapAddr = unwrapped.address,
                                        highlightHeapField = expr.field,
                                        expressionStage = ExpressionTheatreState(
                                            expressionText = "${expr.target.pretty()}.${expr.field}",
                                            resultText = formatDisplay(fieldVal),
                                            badge = "GET FIELD"
                                        )
                                    )
                                    fieldVal
                                }
                                null -> throw RuntimeEvalException(expr.line, "Dangling reference ${unwrapped.address}")
                                else -> throw RuntimeEvalException(expr.line, "No field '${expr.field}' on ${obj.typeName}")
                            }
                        }
                        is StringVal -> {
                            if (expr.field == "length") IntVal(unwrapped.value.length.toLong())
                            else throw RuntimeEvalException(expr.line, "Unknown string property '${expr.field}'")
                        }
                        else -> throw RuntimeEvalException(expr.line, "Cannot read field '${expr.field}' on ${formatDisplay(target)}")
                    }
                }

                is InputExpr -> {
                    val promptStr = expr.prompt?.let { formatForPrint(evalExpr(it)) } ?: ""
                    readInteractiveInput(promptStr, expr.parseMode, expr.line)
                }

                is CallExpr -> evalCall(expr)
                is MethodCallExpr -> evalMethodCall(expr)
            }
        }

        private fun evalBinaryExpr(expr: BinaryExpr): RuntimeValue {
            if (expr.op == "and" || expr.op == "&&") {
                val left = evalExpr(expr.left)
                if (!isTruthy(left)) {
                    emitExprEval(expr, formatDisplay(left), expr.op, "…", "false")
                    return BoolVal(false)
                }
                val right = evalExpr(expr.right)
                val res = BoolVal(isTruthy(right))
                emitExprEval(expr, formatDisplay(left), expr.op, formatDisplay(right), res.display())
                return res
            }
            if (expr.op == "or" || expr.op == "||") {
                val left = evalExpr(expr.left)
                if (isTruthy(left)) {
                    emitExprEval(expr, formatDisplay(left), expr.op, "…", "true")
                    return BoolVal(true)
                }
                val right = evalExpr(expr.right)
                val res = BoolVal(isTruthy(right))
                emitExprEval(expr, formatDisplay(left), expr.op, formatDisplay(right), res.display())
                return res
            }
            val left = evalExpr(expr.left)
            val right = evalExpr(expr.right)
            if (expr.op == "is" || expr.op == "is not") {
                val sameId = (left is RefVal && right is RefVal && left.address == right.address) || (left == right)
                val res = BoolVal(if (expr.op == "is") sameId else !sameId)
                emitExprEval(expr, left.display(), expr.op, right.display(), res.display(), "IDENTITY")
                return res
            }
            if (expr.op == "in" || expr.op == "not in") {
                val item = unwrapValue(left)
                val contains = when (val container = unwrapValue(right)) {
                    is RefVal -> when (val obj = heap[container.address]) {
                        is MutableHeapArray -> obj.elements.any { valuesEqual(unwrapValue(it), item) }
                        is MutableHeapDict -> obj.entries.containsKey(formatForPrint(item))
                        is MutableHeapSet -> obj.elements.containsKey(formatForPrint(item))
                        else -> false
                    }
                    is StringVal -> container.value.contains(formatForPrint(item))
                    else -> false
                }
                val res = BoolVal(if (expr.op == "in") contains else !contains)
                emitExprEval(expr, formatDisplay(left), expr.op, formatDisplay(right), res.display())
                return res
            }
            val res = applyBinaryOp(left, expr.op, right, expr.line)
            emitExprEval(expr, formatDisplay(left), expr.op, formatDisplay(right), formatDisplay(res))
            return res
        }

        private fun evalCall(expr: CallExpr): RuntimeValue {
            // Java super(...) constructor call
            if (expr.callee == "super") {
                val thisRef = callStack.lastOrNull()?.vars?.get("this")?.value as? RefVal
                val inst = thisRef?.let { heap[it.address] as? MutableHeapInstance }
                val parentCls = inst?.superClass?.let { classMap[it] }
                val parentCtor = parentCls?.constructors?.firstOrNull()
                if (parentCtor != null && thisRef != null) {
                    val args = expr.args.map { evalExpr(it) }
                    return invokeFunction(parentCtor, args, receiver = thisRef, callLine = expr.line)
                }
                return NullVal
            }

            when (expr.callee) {
                "len" -> {
                    val arg = evalExpr(expr.args.firstOrNull() ?: throw RuntimeEvalException(expr.line, "len() needs 1 argument"))
                    val res = when (val u = unwrapValue(arg)) {
                        is RefVal -> when (val obj = heap[u.address]) {
                            is MutableHeapArray -> IntVal(obj.elements.size.toLong())
                            is MutableHeapDict -> IntVal(obj.entries.size.toLong())
                            is MutableHeapSet -> IntVal(obj.elements.size.toLong())
                            else -> IntVal(0)
                        }
                        is StringVal -> IntVal(u.value.length.toLong())
                        else -> throw RuntimeEvalException(expr.line, "Object has no len()")
                    }
                    emitExprEval(expr, null, "len", formatDisplay(arg), res.display(), "BUILTIN")
                    return res
                }
                "id" -> {
                    val arg = evalExpr(expr.args.first())
                    return StringVal((arg as? RefVal)?.address ?: arg.display())
                }
                "type" -> {
                    val arg = evalExpr(expr.args.first())
                    val t = if (arg is RefVal) heap[arg.address]?.typeName ?: arg.typeName else arg.typeLabel()
                    return StringVal("<class '$t'>")
                }
                "int" -> {
                    val v = unwrapValue(evalExpr(expr.args.first()))
                    return IntVal(
                        when (v) {
                            is IntVal -> v.value
                            is DoubleVal -> v.value.toLong()
                            is StringVal -> v.value.trim().toLongOrNull()
                                ?: throw ThrownExceptionSignal("ValueError", "Cannot convert '${v.value}' to int", expr.line)
                            is BoolVal -> if (v.value) 1L else 0L
                            else -> 0L
                        }
                    )
                }
                "float", "double" -> {
                    val v = unwrapValue(evalExpr(expr.args.first()))
                    return DoubleVal(
                        when (v) {
                            is DoubleVal -> v.value
                            is IntVal -> v.value.toDouble()
                            is StringVal -> v.value.trim().toDoubleOrNull()
                                ?: throw ThrownExceptionSignal("ValueError", "Cannot convert '${v.value}' to float", expr.line)
                            else -> 0.0
                        }
                    )
                }
                "str" -> return StringVal(formatForPrint(evalExpr(expr.args.first())))
                "abs" -> {
                    val v = unwrapValue(evalExpr(expr.args.first()))
                    return if (v is DoubleVal) DoubleVal(abs(v.value)) else IntVal(abs(asInt(v, expr.line)))
                }
                "min" -> return expr.args.map { unwrapValue(evalExpr(it)) }.minByOrNull { asDouble(it, expr.line) } ?: IntVal(0)
                "max" -> return expr.args.map { unwrapValue(evalExpr(it)) }.maxByOrNull { asDouble(it, expr.line) } ?: IntVal(0)
                "sum" -> {
                    val arg = evalExpr(expr.args.first())
                    val arr = (arg as? RefVal)?.let { heap[it.address] as? MutableHeapArray }
                        ?: throw RuntimeEvalException(expr.line, "sum() expects a list")
                    var total = 0.0
                    var hasDouble = false
                    arr.elements.forEach { e ->
                        val u = unwrapValue(e)
                        if (u is DoubleVal) hasDouble = true
                        total += asDouble(u, expr.line)
                    }
                    return if (hasDouble) DoubleVal(total) else IntVal(total.toLong())
                }
            }

            if (classMap.containsKey(expr.callee)) {
                val isHeap = program.language != CodeLanguage.CPP
                return instantiateClass(expr.callee, expr.args, expr.line, isHeapAllocated = isHeap)
            }

            val fn = funcMap[expr.callee]
                ?: throw RuntimeEvalException(expr.line, "Undefined function '${expr.callee}()'")
            val argValues = expr.args.map { evalExpr(it) }
            val argVars = expr.args.map { if (it is VarExpr) findVar(it.name) else null }
            return invokeFunction(fn, argValues, receiver = null, callLine = expr.line, argSourceVars = argVars)
        }

        private fun evalMethodCall(expr: MethodCallExpr): RuntimeValue {
            if (expr.receiver is VarExpr && expr.receiver.name == "Math") {
                val args = expr.args.map { unwrapValue(evalExpr(it)) }
                return when (expr.method) {
                    "abs" -> if (args.first() is DoubleVal) DoubleVal(abs(asDouble(args.first(), expr.line))) else IntVal(abs(asInt(args.first(), expr.line)))
                    "max" -> if (asDouble(args[0], expr.line) >= asDouble(args[1], expr.line)) args[0] else args[1]
                    "min" -> if (asDouble(args[0], expr.line) <= asDouble(args[1], expr.line)) args[0] else args[1]
                    "pow" -> DoubleVal(asDouble(args[0], expr.line).pow(asDouble(args[1], expr.line)))
                    "sqrt" -> DoubleVal(sqrt(asDouble(args[0], expr.line)))
                    else -> throw RuntimeEvalException(expr.line, "Unsupported Math.${expr.method}()")
                }
            }

            val recv = evalExpr(expr.receiver)
            val unwrappedRecv = unwrapValue(recv)
            if (recv is RefVal) {
                val obj = heap[recv.address]
                if (obj is MutableHeapInstance && obj.typeName == "Scanner") {
                    return when (expr.method) {
                        "nextInt" -> readInteractiveInput("Scanner.nextInt()", InputParseMode.INT, expr.line)
                        "nextDouble" -> readInteractiveInput("Scanner.nextDouble()", InputParseMode.DOUBLE, expr.line)
                        "nextLine", "next" -> readInteractiveInput("Scanner.${expr.method}()", InputParseMode.STRING, expr.line)
                        else -> NullVal
                    }
                }
                if (obj is MutableHeapArray) {
                    return when (expr.method) {
                        "append", "push_back", "add" -> {
                            if (obj.mutability == MutabilityKind.IMMUTABLE) {
                                throw ThrownExceptionSignal("AttributeError", "Cannot mutate immutable ${obj.typeName}", expr.line)
                            }
                            val item = evalExpr(expr.args.first())
                            obj.elements.add(item)
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.OBJECT_MUTATED,
                                narration = "Mutated ${obj.typeName} ${recv.address}: appended ${formatDisplay(item)}",
                                highlightHeapAddr = recv.address,
                                highlightHeapIdx = obj.elements.lastIndex
                            )
                            NullVal
                        }
                        "pop", "pop_back" -> {
                            if (obj.elements.isEmpty()) throw ThrownExceptionSignal("IndexError", "Pop from empty list", expr.line)
                            val removed = obj.elements.removeAt(obj.elements.lastIndex)
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.OBJECT_MUTATED,
                                narration = "Popped ${formatDisplay(removed)} from ${recv.address}",
                                highlightHeapAddr = recv.address
                            )
                            removed
                        }
                        "size", "length" -> IntVal(obj.elements.size.toLong())
                        "get" -> {
                            val idx = asInt(unwrapValue(evalExpr(expr.args.first())), expr.line).toInt()
                            obj.elements.getOrElse(idx) {
                                throw ThrownExceptionSignal("IndexError", "Index $idx out of bounds", expr.line)
                            }
                        }
                        "set" -> {
                            val idx = asInt(unwrapValue(evalExpr(expr.args[0])), expr.line).toInt()
                            val v = evalExpr(expr.args[1])
                            obj.elements[idx] = v
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.ARRAY_ELEMENT_UPDATED,
                                narration = "Set ${recv.address}[$idx] ← ${formatDisplay(v)}",
                                highlightHeapAddr = recv.address,
                                highlightHeapIdx = idx
                            )
                            v
                        }
                        else -> throw RuntimeEvalException(expr.line, "Unsupported method '.${expr.method}()'")
                    }
                }
                if (obj is MutableHeapSet) {
                    return when (expr.method) {
                        "add" -> {
                            val item = unwrapValue(evalExpr(expr.args.first()))
                            val k = formatForPrint(item)
                            obj.elements[k] = item
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.OBJECT_MUTATED,
                                narration = "Added ${item.display()} to set ${recv.address}",
                                highlightHeapAddr = recv.address,
                                highlightHeapField = k
                            )
                            NullVal
                        }
                        "remove", "discard" -> {
                            val item = unwrapValue(evalExpr(expr.args.first()))
                            obj.elements.remove(formatForPrint(item))
                            emit(
                                line = expr.line,
                                kind = StepKind.HEAP,
                                eventType = ExecutionEventType.OBJECT_MUTATED,
                                narration = "Removed ${item.display()} from set ${recv.address}",
                                highlightHeapAddr = recv.address
                            )
                            NullVal
                        }
                        else -> throw RuntimeEvalException(expr.line, "Unsupported set method '.${expr.method}()'")
                    }
                }
                if (obj is MutableHeapDict) {
                    return when (expr.method) {
                        "get" -> {
                            val k = formatForPrint(unwrapValue(evalExpr(expr.args.first())))
                            obj.entries[k]?.second ?: expr.args.getOrNull(1)?.let { evalExpr(it) } ?: NullVal
                        }
                        "keys" -> {
                            val addr = allocateHeapAddress()
                            heap[addr] = MutableHeapArray(addr, "list", obj.entries.values.map { it.first }.toMutableList(), MutabilityKind.MUTABLE, MemoryRegion.PYTHON_OBJECT_SPACE)
                            RefVal(addr, "list")
                        }
                        else -> throw RuntimeEvalException(expr.line, "Unsupported dict method '.${expr.method}()'")
                    }
                }
                if (obj is MutableHeapInstance) {
                    // Polymorphic method lookup along inheritance hierarchy!
                    val methodFn = findMethodInHierarchy(obj.typeName, expr.method)
                        ?: throw RuntimeEvalException(expr.line, "Method '${expr.method}' not found on ${obj.typeName}")
                    val argVals = expr.args.map { evalExpr(it) }
                    val argVars = expr.args.map { if (it is VarExpr) findVar(it.name) else null }
                    return invokeFunction(methodFn, argVals, receiver = recv, callLine = expr.line, argSourceVars = argVars)
                }
            }
            if (unwrappedRecv is StringVal) {
                return when (expr.method) {
                    "length" -> IntVal(unwrappedRecv.value.length.toLong())
                    "upper", "toUpperCase" -> StringVal(unwrappedRecv.value.uppercase())
                    "lower", "toLowerCase" -> StringVal(unwrappedRecv.value.lowercase())
                    "trim", "strip" -> StringVal(unwrappedRecv.value.trim())
                    else -> throw RuntimeEvalException(expr.line, "Unsupported string method '.${expr.method}()'")
                }
            }
            throw RuntimeEvalException(expr.line, "Cannot call '.${expr.method}()' on ${formatDisplay(recv)}")
        }

        private fun findMethodInHierarchy(className: String, methodName: String): FuncDecl? {
            var cur: String? = className
            var guard = 0
            while (cur != null && guard++ < 15) {
                val cls = classMap[cur] ?: break
                cls.methods.firstOrNull { it.name == methodName }?.let { return it }
                cur = cls.superClass
            }
            return null
        }

        private fun findConstructorInHierarchy(className: String): FuncDecl? {
            var cur: String? = className
            var guard = 0
            while (cur != null && guard++ < 15) {
                val cls = classMap[cur] ?: break
                cls.constructors.firstOrNull()?.let { return it }
                cur = cls.superClass
            }
            return null
        }

        private fun collectHierarchyFields(className: String): List<FieldDecl> {
            val chain = mutableListOf<ClassDecl>()
            var cur: String? = className
            var guard = 0
            while (cur != null && guard++ < 15) {
                val cls = classMap[cur] ?: break
                chain.add(cls)
                cur = cls.superClass
            }
            return chain.asReversed().flatMap { cls -> cls.fields.filter { !it.isStatic } }
        }

        private fun instantiateClass(
            className: String,
            args: List<Expr>,
            line: Int,
            isHeapAllocated: Boolean
        ): RefVal {
            val addr = allocateHeapAddress()
            if (className == "Scanner") {
                args.forEach { evalExpr(it) }
                heap[addr] = MutableHeapInstance(addr, "Scanner", null, linkedMapOf("source" to StringVal("System.in")), region = MemoryRegion.HEAP)
                emit(line = line, kind = StepKind.HEAP, eventType = ExecutionEventType.OBJECT_CREATED, narration = "Created Scanner at $addr", highlightHeapAddr = addr)
                return RefVal(addr, "Scanner")
            }
            if (className == "ArrayList") {
                heap[addr] = MutableHeapArray(addr, "ArrayList", mutableListOf(), MutabilityKind.MUTABLE, MemoryRegion.HEAP)
                emit(line = line, kind = StepKind.HEAP, eventType = ExecutionEventType.OBJECT_CREATED, narration = "Created ArrayList at $addr", highlightHeapAddr = addr)
                return RefVal(addr, "ArrayList")
            }

            val cls = classMap[className]
                ?: throw RuntimeEvalException(line, "Unknown class/struct '$className'")
            val fields = LinkedHashMap<String, RuntimeValue>()
            collectHierarchyFields(className).forEach { f ->
                fields[f.name] = f.initializer?.let { evalExpr(it) } ?: defaultValueForType(f.typeName)
            }
            val region = when (program.language) {
                CodeLanguage.PYTHON -> MemoryRegion.PYTHON_OBJECT_SPACE
                CodeLanguage.JAVA -> MemoryRegion.HEAP
                CodeLanguage.CPP -> if (isHeapAllocated) MemoryRegion.HEAP else MemoryRegion.STACK_OBJECT
            }
            val instance = MutableHeapInstance(addr, className, cls.superClass, fields, region = region)
            heap[addr] = instance
            val ref = RefVal(addr, className)

            emit(
                line = line,
                kind = StepKind.HEAP,
                eventType = ExecutionEventType.OBJECT_CREATED,
                narration = "Instantiated $className${cls.superClass?.let { " extends $it" }.orEmpty()} at $addr",
                highlightHeapAddr = addr,
                expressionStage = ExpressionTheatreState(
                    expressionText = "new $className(...)",
                    resultText = addr,
                    badge = "NEW OBJ"
                )
            )

            val argValues = args.map { evalExpr(it) }
            val ctor = findConstructorInHierarchy(className)
            if (ctor != null) {
                invokeFunction(ctor, argValues, receiver = ref, callLine = line)
            } else if (argValues.isNotEmpty() && cls.fields.isNotEmpty()) {
                val instanceFields = cls.fields.filter { !it.isStatic }
                instanceFields.forEachIndexed { i, f ->
                    if (i < argValues.size) instance.fields[f.name] = argValues[i]
                }
                emit(
                    line = line,
                    kind = StepKind.HEAP,
                    eventType = ExecutionEventType.OBJECT_MUTATED,
                    narration = "Initialized $className fields at $addr",
                    highlightHeapAddr = addr
                )
            }
            return ref
        }

        private fun invokeFunction(
            fn: FuncDecl,
            args: List<RuntimeValue>,
            receiver: RefVal?,
            callLine: Int,
            argSourceVars: List<MutableVar?> = emptyList()
        ): RuntimeValue {
            if (callStack.size >= maxStackDepth) {
                throw RuntimeEvalException(callLine, "Stack overflow: max recursion depth ($maxStackDepth) exceeded")
            }
            val receiverType = receiver?.let { heap[it.address]?.typeName }
            val frameTitle = if (receiverType != null && !fn.isConstructor) "$receiverType.${fn.name}()" else "${fn.name}()"
            val frame = MutableFrame(
                id = nextFrameId++,
                functionName = frameTitle,
                callLine = callLine,
                depth = callStack.size
            )

            val params = fn.params
            fun bindParam(p: Param, argIdx: Int) {
                val rawArg = args.getOrElse(argIdx) { NullVal }
                val sourceVar = argSourceVars.getOrNull(argIdx)

                // C++ Pass-by-Reference parameter: int& a
                if (program.language == CodeLanguage.CPP && p.isReference && sourceVar != null) {
                    frame.vars[p.name] = MutableVar(
                        nodeId = "f${frame.id}:${p.name}",
                        name = p.name,
                        typeName = "${p.typeName ?: sourceVar.typeName}&",
                        value = sourceVar.resolvedValue(),
                        memoryAddress = sourceVar.resolvedAddress(),
                        role = VariableRole.PARAMETER,
                        bindingKind = BindingKind.CPP_REFERENCE_ALIAS,
                        aliasTarget = sourceVar
                    )
                    return
                }

                val stored = if (program.language == CodeLanguage.PYTHON) ensurePyObject(rawArg, fn.line) else rawArg
                val addr = if (program.language == CodeLanguage.CPP) allocateStackAddress() else null
                frame.vars[p.name] = MutableVar(
                    nodeId = "f${frame.id}:${p.name}",
                    name = p.name,
                    typeName = p.typeName ?: stored.typeLabel(),
                    value = stored,
                    memoryAddress = addr,
                    role = VariableRole.PARAMETER,
                    bindingKind = bindingKindFor(stored, p.isPointer, p.isReference)
                )
            }

            if (receiver != null) {
                if (program.language == CodeLanguage.PYTHON && params.isNotEmpty() && params.first().name == "self") {
                    frame.vars["self"] = MutableVar(
                        nodeId = "f${frame.id}:self",
                        name = "self",
                        typeName = receiver.typeName,
                        value = receiver,
                        role = VariableRole.PARAMETER,
                        bindingKind = BindingKind.PYTHON_NAME_BINDING
                    )
                    params.drop(1).forEachIndexed { idx, p -> bindParam(p, idx) }
                } else {
                    frame.vars["this"] = MutableVar(
                        nodeId = "f${frame.id}:this",
                        name = "this",
                        typeName = receiver.typeName,
                        value = receiver,
                        role = VariableRole.PARAMETER,
                        bindingKind = if (program.language == CodeLanguage.CPP) BindingKind.CPP_POINTER else BindingKind.JAVA_OBJECT_REF
                    )
                    params.forEachIndexed { idx, p -> bindParam(p, idx) }
                }
            } else {
                params.forEachIndexed { idx, p -> bindParam(p, idx) }
            }

            callStack.add(frame)
            val argsSummaryText = args.joinToString(", ") { formatDisplay(it) }
            val callTreeNodeId = pushCallTreeNode(frameTitle, argsSummaryText, callLine, frame.depth)
            emit(
                line = fn.line,
                kind = StepKind.CALL,
                eventType = ExecutionEventType.STACK_FRAME_CREATED,
                narration = "Called $frameTitle with ($argsSummaryText)",
                expressionStage = ExpressionTheatreState(
                    expressionText = "$frameTitle($argsSummaryText)",
                    resultText = "Frame #${frame.id}",
                    badge = "CALL"
                ),
                controlFlow = ControlFlowState(
                    kind = "CALL",
                    expression = frameTitle,
                    decisionLabel = "Pushed frame (depth ${frame.depth + 1})"
                ),
                isNewFrame = true
            )

            var returned: RuntimeValue = NullVal
            try {
                executeBlock(fn.body)
            } catch (ret: ReturnSignal) {
                returned = ret.value
            } finally {
                releaseCppStackObjects(frame, callLine)
                callStack.removeAt(callStack.lastIndex)
                popCallTreeNode(callTreeNodeId, formatDisplay(returned))
            }

            emit(
                line = callLine,
                kind = StepKind.RETURN,
                eventType = ExecutionEventType.STACK_FRAME_REMOVED,
                narration = "Popped $frameTitle → returned ${formatDisplay(returned)}",
                expressionStage = ExpressionTheatreState(
                    expressionText = frameTitle,
                    resultText = formatDisplay(returned),
                    badge = "POP FRAME"
                ),
                controlFlow = ControlFlowState(
                    kind = "RETURN",
                    expression = frameTitle,
                    decisionLabel = "Returned ${formatDisplay(returned)}"
                )
            )
            return returned
        }

        private fun releaseCppStackObjects(frame: MutableFrame, line: Int) {
            if (program.language != CodeLanguage.CPP || frame.stackOwnedObjects.isEmpty()) return
            for (addr in frame.stackOwnedObjects.asReversed()) {
                val obj = heap[addr] ?: continue
                if (!obj.isDeallocated) {
                    obj.isDeallocated = true
                    emit(
                        line = line,
                        kind = StepKind.HEAP,
                        eventType = ExecutionEventType.MEMORY_RELEASED,
                        narration = "Scope exit destroyed C++ ${obj.typeName} at $addr",
                        highlightHeapAddr = addr
                    )
                    heap.remove(addr)
                }
            }
        }

        private fun ensurePyObject(value: RuntimeValue, line: Int): RefVal {
            if (value is RefVal) return value
            val addr = allocateHeapAddress()
            val pyType = when (value) {
                is IntVal -> "int"
                is DoubleVal -> "float"
                is StringVal -> "str"
                is BoolVal -> "bool"
                is NullVal -> "NoneType"
                else -> value.typeLabel()
            }
            heap[addr] = MutableHeapPrimitive(
                address = addr,
                typeName = pyType,
                value = value,
                mutability = MutabilityKind.IMMUTABLE,
                region = MemoryRegion.PYTHON_OBJECT_SPACE
            )
            return RefVal(addr, pyType)
        }

        private fun unwrapValue(value: RuntimeValue): RuntimeValue {
            if (value is RefVal) {
                val prim = heap[value.address] as? MutableHeapPrimitive
                if (prim != null) return prim.value
            }
            return value
        }

        private fun resolveCinTargetType(targetExpr: Expr): String? {
            return when (targetExpr) {
                is VarExpr -> {
                    val mv = findVar(targetExpr.name) ?: return null
                    val target = mv.aliasTarget ?: mv
                    target.typeName.ifBlank { typeNameFromRuntimeValue(target.value) }
                }
                is IndexExpr -> {
                    // Check heap array's declared element type or existing element's runtime value
                    val containerVal = runCatching { evalExpr(targetExpr.target) }.getOrNull()
                    val arr = (containerVal as? RefVal)?.let { heap[it.address] as? MutableHeapArray }
                    if (arr != null) {
                        val elemType = extractElementTypeName(arr.typeName)
                        if (elemType != null) return elemType
                        val firstElem = arr.elements.firstOrNull()
                        if (firstElem is RefVal) {
                            val nestedArr = heap[firstElem.address] as? MutableHeapArray
                            val nestedElem = nestedArr?.elements?.firstOrNull()
                            if (nestedElem != null) return typeNameFromRuntimeValue(nestedElem)
                        }
                        if (firstElem != null) return typeNameFromRuntimeValue(firstElem)
                    }
                    // Fallback to variable declaration type (e.g. int[], vector<double>)
                    val baseVar = (targetExpr.target as? VarExpr)?.let { findVar(it.name) }
                    baseVar?.typeName?.let { extractElementTypeName(it) }
                }
                is FieldAccessExpr -> {
                    val receiverVal = runCatching { evalExpr(targetExpr.target) }.getOrNull()
                    val inst = (receiverVal as? RefVal)?.let { heap[it.address] as? MutableHeapInstance }
                    if (inst != null) {
                        // Prefer declared field type from class/struct definition
                        var clsName: String? = inst.typeName
                        while (clsName != null) {
                            val decl = classMap[clsName]
                            val fieldDecl = decl?.fields?.firstOrNull { it.name == targetExpr.field }
                            if (fieldDecl?.typeName != null) return fieldDecl.typeName
                            clsName = decl?.superClass
                        }
                        inst.fields[targetExpr.field]?.let { return typeNameFromRuntimeValue(it) }
                    }
                    null
                }
                is DerefExpr -> {
                    val ptrVal = runCatching { evalExpr(targetExpr.pointerExpr) }.getOrNull() as? PointerVal
                    val addr = ptrVal?.targetAddress ?: return null
                    val pointedVar = findVarByAddress(addr)
                    if (pointedVar != null) {
                        return pointedVar.typeName.ifBlank { typeNameFromRuntimeValue(pointedVar.value) }
                    }
                    val primObj = heap[addr] as? MutableHeapPrimitive
                    primObj?.typeName?.ifBlank { typeNameFromRuntimeValue(primObj.value) }
                }
                else -> null
            }
        }

        private fun extractElementTypeName(rawType: String): String? {
            val cleaned = rawType.trim()
            val angleStart = cleaned.indexOf('<')
            val angleEnd = cleaned.lastIndexOf('>')
            if (angleStart >= 0 && angleEnd > angleStart) {
                return cleaned.substring(angleStart + 1, angleEnd).trim()
            }
            val stripped = cleaned.replace("[]", "").trim()
            return stripped.takeIf { it.isNotBlank() && it != "array" && it != "list" && it != "vector" }
        }

        private fun typeNameFromRuntimeValue(value: RuntimeValue): String? = when (unwrapValue(value)) {
            is IntVal -> "int"
            is DoubleVal -> "double"
            is BoolVal -> "bool"
            is CharVal -> "char"
            is StringVal -> "string"
            else -> null
        }

        private fun parseModeForCppType(rawType: String?): InputParseMode {
            val normalized = rawType
                ?.replace("const", "")
                ?.replace("&", "")
                ?.replace("*", "")
                ?.replace("[]", "")
                ?.trim()
                ?.lowercase()
                ?: return InputParseMode.STRING

            return when {
                normalized.contains("double") || normalized.contains("float") -> InputParseMode.DOUBLE
                normalized == "bool" || normalized == "boolean" -> InputParseMode.STRING
                normalized == "char" -> InputParseMode.STRING
                normalized == "string" -> InputParseMode.STRING
                normalized == "size_t" ||
                    normalized == "byte" ||
                    normalized.contains("int") ||
                    normalized.contains("long") ||
                    normalized.contains("short") ||
                    normalized == "unsigned" ||
                    normalized == "signed" -> InputParseMode.INT
                else -> InputParseMode.STRING
            }
        }

        private fun coerceCinValue(readVal: RuntimeValue, rawType: String?): RuntimeValue {
            val normalized = rawType
                ?.replace("const", "")
                ?.replace("&", "")
                ?.replace("*", "")
                ?.trim()
                ?.lowercase()
            return when {
                normalized == "char" && readVal is StringVal && readVal.value.isNotEmpty() -> {
                    CharVal(readVal.value[0])
                }
                (normalized == "bool" || normalized == "boolean") && readVal is StringVal -> {
                    val t = readVal.value.trim().lowercase()
                    BoolVal(t == "true" || t == "1")
                }
                else -> readVal
            }
        }

        private fun readInteractiveInput(prompt: String, mode: InputParseMode, line: Int): RuntimeValue {
            if (prompt.isNotBlank() && program.language == CodeLanguage.PYTHON) {
                consoleEntries.add(
                    ConsoleEntry(
                        id = nextConsoleId++,
                        text = prompt,
                        type = ConsoleEntryType.STDOUT,
                        appendNewline = false
                    )
                )
            }
            if (inputCursor >= inputs.size) {
                val effectivePrompt = prompt.ifBlank { "Enter value (${mode.name.lowercase()}):" }
                emit(
                    line = line,
                    kind = StepKind.INPUT_WAIT,
                    eventType = ExecutionEventType.INPUT_REQUESTED,
                    narration = "Waiting for input",
                    awaitingPrompt = effectivePrompt,
                    expressionStage = ExpressionTheatreState(
                        expressionText = effectivePrompt,
                        resultText = "Awaiting input…",
                        badge = "STDIN"
                    )
                )
                throw NeedInputSignal(effectivePrompt)
            }
            val raw = inputs[inputCursor++]
            // Echo pure raw user input followed by newline, matching standard terminal behavior
            consoleEntries.add(
                ConsoleEntry(
                    id = nextConsoleId++,
                    text = raw,
                    type = ConsoleEntryType.STDIN,
                    appendNewline = true
                )
            )
            return when (mode) {
                InputParseMode.INT -> IntVal(
                    raw.trim().toLongOrNull()
                        ?: raw.trim().toDoubleOrNull()?.toLong()
                        ?: throw RuntimeEvalException(line, "Expected integer input, got \"$raw\"")
                )
                InputParseMode.DOUBLE -> DoubleVal(
                    raw.trim().toDoubleOrNull()
                        ?: throw RuntimeEvalException(line, "Expected number input, got \"$raw\"")
                )
                InputParseMode.STRING -> StringVal(raw)
            }
        }

        private fun applyBinaryOp(leftRaw: RuntimeValue, op: String, rightRaw: RuntimeValue, line: Int): RuntimeValue {
            val left = unwrapValue(leftRaw)
            val right = unwrapValue(rightRaw)
            return when (op) {
                "+" -> when {
                    left is StringVal || right is StringVal -> StringVal(formatForPrint(left) + formatForPrint(right))
                    left is DoubleVal || right is DoubleVal -> DoubleVal(asDouble(left, line) + asDouble(right, line))
                    else -> IntVal(asInt(left, line) + asInt(right, line))
                }
                "-" -> if (left is DoubleVal || right is DoubleVal) DoubleVal(asDouble(left, line) - asDouble(right, line))
                else IntVal(asInt(left, line) - asInt(right, line))
                "*" -> if (left is DoubleVal || right is DoubleVal) DoubleVal(asDouble(left, line) * asDouble(right, line))
                else IntVal(asInt(left, line) * asInt(right, line))
                "/" -> {
                    val r = asDouble(right, line)
                    if (r == 0.0) throw ThrownExceptionSignal("ZeroDivisionError", "Division by zero", line)
                    if (program.language == CodeLanguage.PYTHON) DoubleVal(asDouble(left, line) / r)
                    else if (left is IntVal && right is IntVal) IntVal(left.value / right.value)
                    else DoubleVal(asDouble(left, line) / r)
                }
                "//" -> {
                    val r = asDouble(right, line)
                    if (r == 0.0) throw ThrownExceptionSignal("ZeroDivisionError", "Floor division by zero", line)
                    IntVal(floor(asDouble(left, line) / r).toLong())
                }
                "%" -> {
                    val r = asInt(right, line)
                    if (r == 0L) throw ThrownExceptionSignal("ZeroDivisionError", "Modulo by zero", line)
                    IntVal(asInt(left, line) % r)
                }
                "**" -> {
                    val res = asDouble(left, line).pow(asDouble(right, line))
                    if (left is IntVal && right is IntVal && right.value >= 0) IntVal(res.toLong()) else DoubleVal(res)
                }
                "==" -> BoolVal(valuesEqual(left, right))
                "!=" -> BoolVal(!valuesEqual(left, right))
                "<" -> BoolVal(compareValues(left, right, line) < 0)
                "<=" -> BoolVal(compareValues(left, right, line) <= 0)
                ">" -> BoolVal(compareValues(left, right, line) > 0)
                ">=" -> BoolVal(compareValues(left, right, line) >= 0)
                else -> throw RuntimeEvalException(line, "Unsupported operator '$op'")
            }
        }

        private fun interpolateFString(template: String, line: Int): String {
            val regex = Regex("\\{([^}]+)\\}")
            return regex.replace(template) { match ->
                val exprText = match.groupValues[1].trim()
                val innerTokens = PythonTokenizer(exprText).tokenize()
                val innerProg = PythonParser(innerTokens).parseProgram()
                val stmt = innerProg.topLevelStmts.firstOrNull() as? ExprStmt
                if (stmt != null) formatForPrint(evalExpr(stmt.expr)) else match.value
            }
        }

        private fun upsertFrameVar(name: String, typeName: String, value: RuntimeValue): MutableVar {
            val frame = callStack.lastOrNull()
                ?: throw RuntimeEvalException(1, "No active stack frame for '$name'")
            val existing = frame.vars[name]
            if (existing != null) {
                existing.previousValue = existing.value
                existing.value = value
                existing.bindingKind = bindingKindFor(value, existing.bindingKind == BindingKind.CPP_POINTER, false)
                return existing
            }
            val addr = if (program.language == CodeLanguage.CPP) allocateStackAddress() else null
            val created = MutableVar(
                nodeId = "f${frame.id}:$name",
                name = name,
                typeName = if (program.language == CodeLanguage.PYTHON) "name" else typeName,
                value = value,
                memoryAddress = addr,
                role = VariableRole.LOCAL,
                bindingKind = bindingKindFor(value, false, false)
            )
            frame.vars[name] = created
            return created
        }

        private fun findVar(name: String): MutableVar? {
            val current = callStack.lastOrNull()
            if (current != null && name in current.globalNames) {
                callStack.firstOrNull()?.vars?.get(name)?.let { return it }
            }
            current?.vars?.get(name)?.let { return it }
            globalVars[name]?.let { return it }
            if (program.language == CodeLanguage.PYTHON) {
                callStack.firstOrNull()?.vars?.get(name)?.let { return it }
            }
            return null
        }

        private fun findVarByAddress(address: String): MutableVar? {
            callStack.asReversed().forEach { frame ->
                frame.vars.values.firstOrNull { it.memoryAddress == address && it.aliasTarget == null }?.let { return it }
            }
            globalVars.values.firstOrNull { it.memoryAddress == address }?.let { return it }
            return null
        }

        private fun lookupVar(name: String, line: Int): RuntimeValue {
            findVar(name)?.let { return it.resolvedValue() }
            val current = callStack.lastOrNull()
            val thisRef = current?.vars?.get("this")?.value as? RefVal
            if (thisRef != null) {
                val inst = heap[thisRef.address] as? MutableHeapInstance
                if (inst != null && inst.fields.containsKey(name)) return inst.fields[name]!!
            }
            throw RuntimeEvalException(line, "Undefined variable '$name'")
        }

        private fun bindingKindFor(value: RuntimeValue, isPtr: Boolean, isRef: Boolean): BindingKind = when {
            isRef && program.language == CodeLanguage.CPP -> BindingKind.CPP_REFERENCE_ALIAS
            isPtr || value is PointerVal -> BindingKind.CPP_POINTER
            program.language == CodeLanguage.PYTHON -> BindingKind.PYTHON_NAME_BINDING
            program.language == CodeLanguage.JAVA && (value is RefVal || value is NullVal) -> BindingKind.JAVA_OBJECT_REF
            else -> BindingKind.DIRECT_VALUE
        }

        private fun defaultValueForType(typeName: String?): RuntimeValue = when {
            typeName == null -> NullVal
            typeName.endsWith("*") -> PointerVal(null, typeName.removeSuffix("*"))
            typeName in setOf("int", "long", "long long", "short", "byte", "unsigned int") -> IntVal(0)
            typeName in setOf("double", "float") -> DoubleVal(0.0)
            typeName in setOf("bool", "boolean") -> BoolVal(false)
            typeName == "char" -> CharVal('\u0000')
            typeName in setOf("String", "string") -> StringVal("")
            else -> NullVal
        }

        private fun formatDisplay(value: RuntimeValue): String {
            if (value is RefVal) {
                val obj = heap[value.address]
                if (obj is MutableHeapPrimitive) return obj.value.display()
            }
            return value.display()
        }

        private fun formatForPrint(value: RuntimeValue): String = when (val u = unwrapValue(value)) {
            is StringVal -> u.value
            is CharVal -> u.value.toString()
            is IntVal -> u.value.toString()
            is DoubleVal -> u.display()
            is BoolVal -> if (program.language == CodeLanguage.PYTHON) {
                if (u.value) "True" else "False"
            } else u.value.toString()
            is NullVal -> if (program.language == CodeLanguage.PYTHON) "None" else "null"
            is PointerVal -> u.display()
            is RefVal -> when (val obj = heap[u.address]) {
                is MutableHeapArray -> {
                    val (l, r) = if (obj.typeName == "tuple") "(" to ")" else "[" to "]"
                    "$l${obj.elements.joinToString(", ") { formatForPrint(it) }}$r"
                }
                is MutableHeapDict -> "{${obj.entries.values.joinToString(", ") { "${it.first.display()}: ${formatForPrint(it.second)}" }}}"
                is MutableHeapSet -> "{${obj.elements.values.joinToString(", ") { formatForPrint(it) }}}"
                is MutableHeapInstance -> "${obj.typeName}(${obj.fields.entries.joinToString(", ") { "${it.key}=${formatDisplay(it.value)}" }})"
                is MutableHeapPrimitive -> formatForPrint(obj.value)
                null -> u.address
            }
        }

        private fun isTruthy(v: RuntimeValue): Boolean = when (val u = unwrapValue(v)) {
            is BoolVal -> u.value
            is IntVal -> u.value != 0L
            is DoubleVal -> u.value != 0.0
            is StringVal -> u.value.isNotEmpty()
            is NullVal -> false
            is PointerVal -> u.targetAddress != null
            is RefVal -> true
            is CharVal -> u.value != '\u0000'
        }

        private fun asInt(v: RuntimeValue, line: Int): Long = when (val u = unwrapValue(v)) {
            is IntVal -> u.value
            is DoubleVal -> u.value.toLong()
            is BoolVal -> if (u.value) 1L else 0L
            is CharVal -> u.value.code.toLong()
            else -> throw RuntimeEvalException(line, "Expected integer, found ${formatDisplay(v)}")
        }

        private fun asDouble(v: RuntimeValue, line: Int): Double = when (val u = unwrapValue(v)) {
            is IntVal -> u.value.toDouble()
            is DoubleVal -> u.value
            is BoolVal -> if (u.value) 1.0 else 0.0
            else -> throw RuntimeEvalException(line, "Expected number, found ${formatDisplay(v)}")
        }

        private fun valuesEqual(aRaw: RuntimeValue, bRaw: RuntimeValue): Boolean {
            val a = unwrapValue(aRaw)
            val b = unwrapValue(bRaw)
            return when {
                a is IntVal && b is DoubleVal -> a.value.toDouble() == b.value
                a is DoubleVal && b is IntVal -> a.value == b.value.toDouble()
                else -> a == b
            }
        }

        private fun compareValues(aRaw: RuntimeValue, bRaw: RuntimeValue, line: Int): Int {
            val a = unwrapValue(aRaw)
            val b = unwrapValue(bRaw)
            return when {
                a is StringVal && b is StringVal -> a.value.compareTo(b.value)
                else -> asDouble(a, line).compareTo(asDouble(b, line))
            }
        }

        private fun allocateStackAddress(): String {
            val addr = "0x${nextStackAddr.toString(16).uppercase()}"
            nextStackAddr -= 4
            return addr
        }

        private fun allocateHeapAddress(): String {
            val hex = nextHeapAddr.toString(16).uppercase()
            nextHeapAddr += if (program.language == CodeLanguage.CPP) 0x10 else 1
            return when (program.language) {
                CodeLanguage.PYTHON -> "id:0x$hex"
                CodeLanguage.CPP -> "0x$hex"
                CodeLanguage.JAVA -> "@0x$hex"
            }
        }

        private fun emitExprEval(
            expr: Expr,
            left: String?,
            op: String,
            right: String?,
            result: String,
            badge: String = "EVAL"
        ) {
            emit(
                line = expr.line,
                kind = StepKind.EXPRESSION,
                eventType = ExecutionEventType.EXPRESSION_EVALUATED,
                narration = "Evaluated ${expr.pretty()} → $result",
                expressionStage = ExpressionTheatreState(
                    expressionText = expr.pretty(),
                    leftOperand = left,
                    operator = op,
                    rightOperand = right,
                    resultText = result,
                    badge = badge
                )
            )
        }

        private fun buildVarSlot(
            mv: MutableVar,
            highlightNodeId: String?,
            justCreatedNodeId: String?,
            justUpdatedNodeId: String?
        ): VariableSlot {
            val resolved = mv.resolvedValue()
            val targetAddr = when {
                mv.aliasTarget != null -> mv.aliasTarget!!.resolvedAddress()
                resolved is PointerVal -> resolved.targetAddress
                resolved is RefVal -> resolved.address
                else -> null
            }
            return VariableSlot(
                nodeId = mv.nodeId,
                name = mv.name,
                typeName = mv.typeName,
                value = resolved,
                previousValue = mv.previousValue,
                memoryAddress = mv.resolvedAddress(),
                role = mv.role,
                bindingKind = mv.bindingKind,
                targetAddress = targetAddr,
                aliasTargetLabel = mv.aliasTarget?.name,
                isHighlighted = mv.nodeId == highlightNodeId,
                justCreated = mv.nodeId == justCreatedNodeId,
                justUpdated = mv.nodeId == justUpdatedNodeId
            )
        }

        private fun emit(
            line: Int,
            kind: StepKind,
            eventType: ExecutionEventType,
            narration: String,
            highlightNodeId: String? = null,
            justCreatedNodeId: String? = null,
            justUpdatedNodeId: String? = null,
            highlightHeapAddr: String? = null,
            highlightHeapIdx: Int? = null,
            highlightHeapField: String? = null,
            prevFieldVal: String? = null,
            expressionStage: ExpressionTheatreState? = null,
            controlFlow: ControlFlowState? = null,
            awaitingPrompt: String? = null,
            errorMessage: String? = null,
            isNewFrame: Boolean = false,
            isReturningFrame: Boolean = false
        ) {
            if (snapshots.size >= maxSteps) {
                throw RuntimeEvalException(line, "Execution paused: step limit ($maxSteps steps) reached")
            }

            val evt = ExecutionEvent(
                id = nextEventId++,
                type = eventType,
                line = line,
                language = program.language,
                summary = narration
            )
            events.add(evt)

            // Reference counting for Python Object Space & building active visual arrow links
            val refCounts = mutableMapOf<String, Int>()
            val links = mutableListOf<MemoryLink>()

            fun collectLinks(mv: MutableVar) {
                val isHl = mv.nodeId == highlightNodeId
                when {
                    mv.aliasTarget != null -> {
                        links.add(
                            MemoryLink(
                                fromNodeId = mv.nodeId,
                                toNodeId = mv.aliasTarget!!.nodeId,
                                kind = LinkKind.CPP_REFERENCE,
                                label = "&${mv.name}",
                                isHighlighted = isHl
                            )
                        )
                    }
                    mv.value is PointerVal -> {
                        val addr = (mv.value as PointerVal).targetAddress ?: return
                        val targetVar = findVarByAddress(addr)
                        val toId = targetVar?.nodeId ?: "heap:$addr"
                        refCounts[addr] = (refCounts[addr] ?: 0) + 1
                        links.add(
                            MemoryLink(
                                fromNodeId = mv.nodeId,
                                toNodeId = toId,
                                kind = LinkKind.CPP_POINTER,
                                label = "*${mv.name}",
                                isHighlighted = isHl || addr == highlightHeapAddr
                            )
                        )
                    }
                    mv.value is RefVal -> {
                        val addr = (mv.value as RefVal).address
                        refCounts[addr] = (refCounts[addr] ?: 0) + 1
                        val linkKind = when (program.language) {
                            CodeLanguage.PYTHON -> LinkKind.PYTHON_BINDING
                            CodeLanguage.JAVA -> LinkKind.JAVA_REFERENCE
                            CodeLanguage.CPP -> LinkKind.CPP_POINTER
                        }
                        links.add(
                            MemoryLink(
                                fromNodeId = mv.nodeId,
                                toNodeId = "heap:$addr",
                                kind = linkKind,
                                label = mv.name,
                                isHighlighted = isHl || addr == highlightHeapAddr
                            )
                        )
                    }
                }
            }

            globalVars.values.forEach { collectLinks(it) }
            staticClassFields.values.forEach { map -> map.values.forEach { collectLinks(it) } }
            callStack.forEach { frame -> frame.vars.values.forEach { collectLinks(it) } }

            // Also count internal references inside arrays/dicts/instances (for nested lists & 2D arrays)
            val nestedMatrixIds = mutableSetOf<String>()
            heap.values.forEach { obj ->
                when (obj) {
                    is MutableHeapArray -> obj.elements.forEach { el ->
                        if (el is RefVal) refCounts[el.address] = (refCounts[el.address] ?: 0) + 1
                    }
                    is MutableHeapDict -> obj.entries.values.forEach { (_, v) ->
                        if (v is RefVal) refCounts[v.address] = (refCounts[v.address] ?: 0) + 1
                    }
                    is MutableHeapInstance -> obj.fields.values.forEach { v ->
                        if (v is RefVal) refCounts[v.address] = (refCounts[v.address] ?: 0) + 1
                    }
                    else -> {}
                }
            }

            val topFrameId = callStack.lastOrNull()?.id
            val stackSnap = callStack.map { frame ->
                StackFrameSnapshot(
                    id = frame.id,
                    functionName = frame.functionName,
                    callLine = frame.callLine,
                    depth = frame.depth,
                    variables = frame.vars.values.map { mv ->
                        buildVarSlot(mv, highlightNodeId, justCreatedNodeId, justUpdatedNodeId)
                    },
                    returnValue = frame.returnValue,
                    isReturning = isReturningFrame && frame.id == topFrameId,
                    isNewFrame = isNewFrame && frame.id == topFrameId
                )
            }

            val globalsSnap = globalVars.values.map { mv ->
                buildVarSlot(mv, highlightNodeId, justCreatedNodeId, justUpdatedNodeId)
            }

            val staticSnap = staticClassFields.entries.map { (clsName, fieldsMap) ->
                StaticClassSnapshot(
                    className = clsName,
                    fields = fieldsMap.values.map { mv ->
                        buildVarSlot(mv, highlightNodeId, justCreatedNodeId, justUpdatedNodeId)
                    }
                )
            }

            // Build heap snapshots (detect 2D arrays automatically to render clean matrix grids!)
            val heapSnap = heap.values.mapNotNull { obj ->
                val count = refCounts[obj.address] ?: 0
                val isTarget = obj.address == highlightHeapAddr
                // In Python, keep live referenced objects (or currently highlighted/deallocated objects)
                if (program.language == CodeLanguage.PYTHON && count == 0 && !isTarget && !obj.isDeallocated) {
                    return@mapNotNull null
                }
                if (obj is MutableHeapArray && obj.elements.isNotEmpty() && obj.elements.all { it is RefVal && heap[it.address] is MutableHeapArray }) {
                    val rows = obj.elements.map { el ->
                        val rowArr = heap[(el as RefVal).address] as MutableHeapArray
                        nestedMatrixIds.add(el.address)
                        rowArr.elements.toList()
                    }
                    HeapArraySnapshot(
                        address = obj.address,
                        typeName = obj.typeName,
                        elements = obj.elements.toList(),
                        matrixRows = rows,
                        highlightedIndex = if (isTarget) highlightHeapIdx else null,
                        mutability = obj.mutability,
                        region = obj.region,
                        isDeallocated = obj.isDeallocated,
                        isHighlighted = isTarget,
                        refCount = count
                    )
                } else {
                    obj.snapshot(
                        isHighlighted = isTarget,
                        highlightIdx = if (isTarget) highlightHeapIdx else null,
                        highlightField = if (isTarget) highlightHeapField else null,
                        prevFieldVal = if (isTarget) prevFieldVal else null,
                        refCount = count
                    )
                }
            }.filterNot { it.address in nestedMatrixIds }

            val activeSubExpr = when {
                expressionStage != null && expressionStage.expressionText.isNotBlank() -> expressionStage.expressionText
                controlFlow != null && controlFlow.expression.isNotBlank() -> controlFlow.expression
                else -> null
            }

            // Build cross-quadrant ActorFlowState for Jeliot 3 spring actor flights
            val actorFlow = if (expressionStage != null) {
                val flowSources = evalSourceRefs.takeLast(2)
                val destRef = when {
                    highlightNodeId != null -> {
                        val destQuad = if (highlightNodeId.startsWith("global:") || highlightNodeId.startsWith("static:")) {
                            TheaterQuadrant.CONSTANT_AREA
                        } else {
                            TheaterQuadrant.METHOD_AREA
                        }
                        ActorTokenRef(
                            nodeId = highlightNodeId,
                            quadrant = destQuad,
                            label = expressionStage.targetName ?: highlightNodeId.substringAfter(":"),
                            valueText = expressionStage.resultText
                        )
                    }
                    highlightHeapAddr != null && kind == StepKind.HEAP -> {
                        ActorTokenRef(
                            nodeId = "heap:$highlightHeapAddr",
                            quadrant = TheaterQuadrant.INSTANCE_AREA,
                            label = expressionStage.targetName ?: highlightHeapAddr,
                            valueText = expressionStage.resultText
                        )
                    }
                    else -> null
                }
                ActorFlowState(
                    sources = flowSources,
                    operator = expressionStage.operator,
                    resultText = expressionStage.resultText,
                    destination = destRef,
                    actionLabel = expressionStage.badge
                )
            } else null

            // Clear consumed source refs after statement-completing steps
            if (kind == StepKind.VARIABLE || kind == StepKind.HEAP || kind == StepKind.OUTPUT ||
                kind == StepKind.BRANCH || kind == StepKind.CALL || kind == StepKind.RETURN || kind == StepKind.FINISHED
            ) {
                evalSourceRefs.clear()
            }

            val constantsSnap = recentConstants.takeLast(6)

            snapshots.add(
                ExecutionSnapshot(
                    stepIndex = snapshots.size,
                    line = line,
                    kind = kind,
                    event = evt,
                    memoryModel = memoryModel,
                    sourceLineText = sourceLines.getOrNull(line - 1)?.trim().orEmpty(),
                    narration = narration,
                    globalVariables = globalsSnap,
                    staticClasses = staticSnap,
                    callStack = stackSnap,
                    heap = heapSnap,
                    links = links,
                    expressionStage = expressionStage,
                    controlFlow = controlFlow,
                    consoleEntries = consoleEntries.toList(),
                    awaitingInputPrompt = awaitingPrompt,
                    errorMessage = errorMessage,
                    activeSubExpression = activeSubExpr,
                    spawnedConstants = constantsSnap,
                    actorFlow = actorFlow,
                    callTree = callTreeNodes.toList()
                )
            )
        }
    }
}
