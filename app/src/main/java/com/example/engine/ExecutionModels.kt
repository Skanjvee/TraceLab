package com.example.engine

enum class ExecutionMemoryModel(
    val title: String,
    val subtitle: String,
    val stackTitle: String,
    val heapTitle: String
) {
    CPP_MEMORY_MODEL(
        title = "C++ Memory Model",
        subtitle = "Stack frames with addresses, pointers (*), reference aliases (&), and dynamic heap",
        stackTitle = "Stack Frames",
        heapTitle = "Heap & Objects"
    ),
    PYTHON_BINDING_MODEL(
        title = "Python Object Model",
        subtitle = "Names in frames bound by references to mutable & immutable PyObjects",
        stackTitle = "Namespaces & Frames",
        heapTitle = "Python Object Space"
    ),
    JAVA_REFERENCE_MODEL(
        title = "Java JVM Model",
        subtitle = "Primitives on stack, objects & arrays on heap, static fields in Class Area",
        stackTitle = "JVM Call Stack",
        heapTitle = "Java Heap"
    )
}

enum class ExecutionEventType {
    PROGRAM_STARTED,
    VARIABLE_CREATED,
    VARIABLE_UPDATED,
    VARIABLE_REMOVED,
    OBJECT_CREATED,
    OBJECT_MUTATED,
    REFERENCE_CREATED,
    POINTER_UPDATED,
    EXPRESSION_EVALUATED,
    FUNCTION_ENTERED,
    FUNCTION_EXITED,
    STACK_FRAME_CREATED,
    STACK_FRAME_REMOVED,
    ARRAY_ELEMENT_ACCESSED,
    ARRAY_ELEMENT_UPDATED,
    CONDITION_EVALUATED,
    LOOP_ITERATION,
    OUTPUT_GENERATED,
    INPUT_REQUESTED,
    INPUT_RECEIVED,
    EXCEPTION_RAISED,
    MEMORY_ALLOCATED,
    MEMORY_RELEASED,
    PROGRAM_FINISHED
}

data class ExecutionEvent(
    val id: Int,
    val type: ExecutionEventType,
    val line: Int,
    val language: CodeLanguage,
    val summary: String,
    val metadata: Map<String, String> = emptyMap()
)

sealed interface RuntimeValue {
    fun display(): String
    fun typeLabel(): String
}

data class IntVal(val value: Long) : RuntimeValue {
    override fun display(): String = value.toString()
    override fun typeLabel(): String = "int"
}

data class DoubleVal(val value: Double) : RuntimeValue {
    override fun display(): String {
        return if (value % 1.0 == 0.0) String.format("%.1f", value)
        else String.format("%.4f", value).trimEnd('0').trimEnd('.')
    }
    override fun typeLabel(): String = "double"
}

data class CharVal(val value: Char) : RuntimeValue {
    override fun display(): String = "'$value'"
    override fun typeLabel(): String = "char"
}

data class StringVal(val value: String) : RuntimeValue {
    override fun display(): String = "\"$value\""
    override fun typeLabel(): String = "str"
}

data class BoolVal(val value: Boolean) : RuntimeValue {
    override fun display(): String = value.toString()
    override fun typeLabel(): String = "bool"
}

data object NullVal : RuntimeValue {
    override fun display(): String = "null"
    override fun typeLabel(): String = "null"
}

data class RefVal(val address: String, val typeName: String) : RuntimeValue {
    override fun display(): String = address
    override fun typeLabel(): String = typeName
}

data class PointerVal(
    val targetAddress: String?,
    val pointedType: String,
    val targetLabel: String? = null
) : RuntimeValue {
    override fun display(): String = targetAddress ?: "nullptr"
    override fun typeLabel(): String = "$pointedType*"
}

enum class VariableRole {
    GLOBAL,
    LOCAL,
    PARAMETER,
    STATIC_FIELD,
    RETURN_VALUE
}

enum class BindingKind {
    DIRECT_VALUE,
    CPP_POINTER,
    CPP_REFERENCE_ALIAS,
    PYTHON_NAME_BINDING,
    JAVA_OBJECT_REF
}

enum class MutabilityKind {
    MUTABLE,
    IMMUTABLE
}

enum class MemoryRegion {
    HEAP,
    STACK_OBJECT,
    PYTHON_OBJECT_SPACE
}

enum class LinkKind {
    CPP_POINTER,
    CPP_REFERENCE,
    PYTHON_BINDING,
    JAVA_REFERENCE
}

data class MemoryLink(
    val fromNodeId: String,
    val toNodeId: String,
    val kind: LinkKind,
    val label: String,
    val isHighlighted: Boolean = false
)

sealed interface HeapObjectSnapshot {
    val address: String
    val typeName: String
    val mutability: MutabilityKind
    val region: MemoryRegion
    val isDeallocated: Boolean
    val isHighlighted: Boolean
    val refCount: Int
}

data class HeapArraySnapshot(
    override val address: String,
    override val typeName: String,
    val elements: List<RuntimeValue>,
    val matrixRows: List<List<RuntimeValue>>? = null,
    val highlightedIndex: Int? = null,
    val highlightedCol: Int? = null,
    override val mutability: MutabilityKind = MutabilityKind.MUTABLE,
    override val region: MemoryRegion = MemoryRegion.HEAP,
    override val isDeallocated: Boolean = false,
    override val isHighlighted: Boolean = false,
    override val refCount: Int = 1
) : HeapObjectSnapshot

data class HeapDictSnapshot(
    override val address: String,
    override val typeName: String = "dict",
    val entries: List<Pair<RuntimeValue, RuntimeValue>>,
    val highlightedKey: String? = null,
    override val mutability: MutabilityKind = MutabilityKind.MUTABLE,
    override val region: MemoryRegion = MemoryRegion.PYTHON_OBJECT_SPACE,
    override val isDeallocated: Boolean = false,
    override val isHighlighted: Boolean = false,
    override val refCount: Int = 1
) : HeapObjectSnapshot

data class HeapSetSnapshot(
    override val address: String,
    override val typeName: String = "set",
    val elements: List<RuntimeValue>,
    val highlightedValue: String? = null,
    override val mutability: MutabilityKind = MutabilityKind.MUTABLE,
    override val region: MemoryRegion = MemoryRegion.PYTHON_OBJECT_SPACE,
    override val isDeallocated: Boolean = false,
    override val isHighlighted: Boolean = false,
    override val refCount: Int = 1
) : HeapObjectSnapshot

data class HeapInstanceSnapshot(
    override val address: String,
    override val typeName: String,
    val superClass: String? = null,
    val fields: Map<String, RuntimeValue>,
    val highlightedField: String? = null,
    val previousFieldValue: String? = null,
    override val mutability: MutabilityKind = MutabilityKind.MUTABLE,
    override val region: MemoryRegion = MemoryRegion.HEAP,
    override val isDeallocated: Boolean = false,
    override val isHighlighted: Boolean = false,
    override val refCount: Int = 1
) : HeapObjectSnapshot

data class HeapPrimitiveBoxSnapshot(
    override val address: String,
    override val typeName: String,
    val value: RuntimeValue,
    val previousValue: RuntimeValue? = null,
    override val mutability: MutabilityKind = MutabilityKind.IMMUTABLE,
    override val region: MemoryRegion = MemoryRegion.PYTHON_OBJECT_SPACE,
    override val isDeallocated: Boolean = false,
    override val isHighlighted: Boolean = false,
    override val refCount: Int = 1
) : HeapObjectSnapshot

data class VariableSlot(
    val nodeId: String,
    val name: String,
    val typeName: String,
    val value: RuntimeValue,
    val previousValue: RuntimeValue? = null,
    val memoryAddress: String? = null,
    val role: VariableRole = VariableRole.LOCAL,
    val bindingKind: BindingKind = BindingKind.DIRECT_VALUE,
    val targetAddress: String? = null,
    val aliasTargetLabel: String? = null,
    val isHighlighted: Boolean = false,
    val justCreated: Boolean = false,
    val justUpdated: Boolean = false
)

data class StaticClassSnapshot(
    val className: String,
    val fields: List<VariableSlot>
)

data class StackFrameSnapshot(
    val id: Int,
    val functionName: String,
    val callLine: Int,
    val depth: Int,
    val variables: List<VariableSlot>,
    val returnValue: RuntimeValue? = null,
    val isReturning: Boolean = false,
    val isNewFrame: Boolean = false
)

data class ExpressionTheatreState(
    val expressionText: String,
    val leftOperand: String? = null,
    val operator: String? = null,
    val rightOperand: String? = null,
    val resultText: String,
    val oldValueText: String? = null,
    val targetName: String? = null,
    val badge: String = "EVAL"
)

data class ControlFlowState(
    val kind: String, // IF, SWITCH, FOR, WHILE, DO_WHILE, TRY, CALL, RETURN
    val expression: String,
    val decisionLabel: String,
    val branchTaken: Boolean? = null,
    val iterationNumber: Int? = null
)

enum class ConsoleEntryType {
    STDOUT,
    STDIN,
    SYSTEM,
    ERROR
}

data class ConsoleEntry(
    val id: Int,
    val text: String,
    val type: ConsoleEntryType,
    val appendNewline: Boolean = true
)

enum class StepKind {
    START,
    LINE,
    EXPRESSION,
    VARIABLE,
    BRANCH,
    CALL,
    RETURN,
    HEAP,
    OUTPUT,
    INPUT_WAIT,
    INPUT_RECEIVED,
    FINISHED,
    ERROR
}

enum class TheaterQuadrant {
    METHOD_AREA,
    EXPRESSION_AREA,
    CONSTANT_AREA,
    INSTANCE_AREA
}

data class ConstantActor(
    val nodeId: String,
    val valueText: String,
    val typeName: String,
    val line: Int,
    val isActive: Boolean = false
)

data class ActorTokenRef(
    val nodeId: String,
    val quadrant: TheaterQuadrant,
    val label: String,
    val valueText: String
)

data class ActorFlowState(
    val sources: List<ActorTokenRef> = emptyList(),
    val operator: String? = null,
    val resultText: String,
    val destination: ActorTokenRef? = null,
    val actionLabel: String = "EVAL"
)

data class CallTreeNode(
    val id: Int,
    val parentId: Int?,
    val functionName: String,
    val argsSummary: String,
    val returnValue: String? = null,
    val callLine: Int,
    val depth: Int,
    val isActive: Boolean = false,
    val isCompleted: Boolean = false
)

data class ExecutionSnapshot(
    val stepIndex: Int,
    val line: Int,
    val kind: StepKind,
    val event: ExecutionEvent,
    val memoryModel: ExecutionMemoryModel,
    val sourceLineText: String,
    val narration: String,
    val globalVariables: List<VariableSlot> = emptyList(),
    val staticClasses: List<StaticClassSnapshot> = emptyList(),
    val callStack: List<StackFrameSnapshot>,
    val heap: List<HeapObjectSnapshot>,
    val links: List<MemoryLink> = emptyList(),
    val expressionStage: ExpressionTheatreState?,
    val controlFlow: ControlFlowState? = null,
    val consoleEntries: List<ConsoleEntry>,
    val awaitingInputPrompt: String? = null,
    val errorMessage: String? = null,
    val activeSubExpression: String? = null,
    val spawnedConstants: List<ConstantActor> = emptyList(),
    val actorFlow: ActorFlowState? = null,
    val callTree: List<CallTreeNode> = emptyList()
)

enum class ExecutionStatus {
    IDLE,
    READY,
    PLAYING,
    PAUSED,
    AWAITING_INPUT,
    FINISHED,
    ERROR
}

data class ExecutionTraceResult(
    val snapshots: List<ExecutionSnapshot>,
    val events: List<ExecutionEvent> = emptyList(),
    val awaitingInputPrompt: String? = null,
    val errorMessage: String? = null,
    val completed: Boolean = false
)
