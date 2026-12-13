package com.example.engine

data class Program(
    val language: CodeLanguage,
    val classes: List<ClassDecl>,
    val functions: List<FuncDecl>,
    val topLevelStmts: List<Stmt>
)

data class Param(
    val name: String,
    val typeName: String? = null,
    val isReference: Boolean = false,
    val isPointer: Boolean = false
)

data class ClassDecl(
    val name: String,
    val superClass: String? = null,
    val fields: List<FieldDecl>,
    val constructors: List<FuncDecl>,
    val methods: List<FuncDecl>,
    val destructor: FuncDecl? = null,
    val line: Int
)

data class FieldDecl(
    val name: String,
    val typeName: String?,
    val initializer: Expr?,
    val isStatic: Boolean = false,
    val line: Int
)

data class FuncDecl(
    val name: String,
    val params: List<Param>,
    val body: List<Stmt>,
    val returnType: String? = null,
    val isStatic: Boolean = false,
    val isConstructor: Boolean = false,
    val isDestructor: Boolean = false,
    val line: Int
)

data class SwitchCase(
    val matchExpr: Expr?, // null means default:
    val body: List<Stmt>,
    val line: Int
)

sealed interface Stmt {
    val line: Int
}

data class VarDeclStmt(
    val name: String,
    val typeName: String?,
    val initializer: Expr?,
    val isPointer: Boolean = false,
    val isReference: Boolean = false,
    val isStatic: Boolean = false,
    val isGlobal: Boolean = false,
    override val line: Int
) : Stmt

data class MultiStmt(
    val stmts: List<Stmt>,
    override val line: Int
) : Stmt

data class AssignStmt(
    val name: String,
    val operator: String,
    val value: Expr,
    override val line: Int
) : Stmt

data class TupleUnpackAssignStmt(
    val targets: List<Expr>,
    val values: List<Expr>,
    override val line: Int
) : Stmt

data class DerefAssignStmt(
    val pointerExpr: Expr,
    val operator: String,
    val value: Expr,
    override val line: Int
) : Stmt

data class IndexAssignStmt(
    val target: Expr,
    val index: Expr,
    val operator: String,
    val value: Expr,
    override val line: Int
) : Stmt

data class FieldAssignStmt(
    val target: Expr,
    val field: String,
    val operator: String,
    val value: Expr,
    override val line: Int
) : Stmt

data class GlobalDeclStmt(
    val names: List<String>,
    override val line: Int
) : Stmt

data class DeleteStmt(
    val target: Expr,
    val isArray: Boolean = false,
    override val line: Int
) : Stmt

data class IfStmt(
    val condition: Expr,
    val thenBranch: List<Stmt>,
    val elseBranch: List<Stmt>,
    override val line: Int
) : Stmt

data class SwitchStmt(
    val subject: Expr,
    val cases: List<SwitchCase>,
    override val line: Int
) : Stmt

data class WhileStmt(
    val condition: Expr,
    val body: List<Stmt>,
    override val line: Int
) : Stmt

data class DoWhileStmt(
    val body: List<Stmt>,
    val condition: Expr,
    override val line: Int
) : Stmt

data class ForRangeStmt(
    val varName: String,
    val iterable: Expr,
    val body: List<Stmt>,
    override val line: Int
) : Stmt

data class ForClassicStmt(
    val init: Stmt?,
    val condition: Expr?,
    val update: Stmt?,
    val body: List<Stmt>,
    override val line: Int
) : Stmt

data class TryCatchStmt(
    val tryBody: List<Stmt>,
    val catchVarName: String?,
    val catchTypeName: String?,
    val catchBody: List<Stmt>,
    val finallyBody: List<Stmt> = emptyList(),
    override val line: Int
) : Stmt

data class ThrowStmt(
    val expr: Expr?,
    override val line: Int
) : Stmt

data class ReturnStmt(
    val value: Expr?,
    override val line: Int
) : Stmt

data class PrintStmt(
    val args: List<Expr>,
    val appendNewline: Boolean,
    val separator: String,
    override val line: Int
) : Stmt

data class CinStmt(
    val targets: List<Expr>,
    val isLineRead: Boolean = false,
    override val line: Int
) : Stmt

data class ExprStmt(
    val expr: Expr,
    override val line: Int
) : Stmt

data class BreakStmt(override val line: Int) : Stmt
data class ContinueStmt(override val line: Int) : Stmt

sealed interface Expr {
    val line: Int
    fun pretty(): String
}

data class IntLit(val value: Long, override val line: Int) : Expr {
    override fun pretty(): String = value.toString()
}

data class DoubleLit(val value: Double, override val line: Int) : Expr {
    override fun pretty(): String = value.toString()
}

data class CharLit(val value: Char, override val line: Int) : Expr {
    override fun pretty(): String = "'$value'"
}

data class StringLit(val value: String, val isFString: Boolean = false, override val line: Int) : Expr {
    override fun pretty(): String = "\"$value\""
}

data class BoolLit(val value: Boolean, override val line: Int) : Expr {
    override fun pretty(): String = value.toString()
}

data class NullLit(override val line: Int) : Expr {
    override fun pretty(): String = "null"
}

data class VarExpr(val name: String, override val line: Int) : Expr {
    override fun pretty(): String = name
}

data class UnaryExpr(val op: String, val operand: Expr, override val line: Int) : Expr {
    override fun pretty(): String = "$op${operand.pretty()}"
}

data class AddressOfExpr(val targetName: String, override val line: Int) : Expr {
    override fun pretty(): String = "&$targetName"
}

data class DerefExpr(val pointerExpr: Expr, override val line: Int) : Expr {
    override fun pretty(): String = "*${pointerExpr.pretty()}"
}

data class CastExpr(val targetType: String, val operand: Expr, override val line: Int) : Expr {
    override fun pretty(): String = "($targetType)${operand.pretty()}"
}

data class TernaryExpr(
    val condition: Expr,
    val thenExpr: Expr,
    val elseExpr: Expr,
    override val line: Int
) : Expr {
    override fun pretty(): String = "${condition.pretty()} ? ${thenExpr.pretty()} : ${elseExpr.pretty()}"
}

data class PostfixExpr(val name: String, val op: String, override val line: Int) : Expr {
    override fun pretty(): String = "$name$op"
}

data class BinaryExpr(val left: Expr, val op: String, val right: Expr, override val line: Int) : Expr {
    override fun pretty(): String = "${left.pretty()} $op ${right.pretty()}"
}

data class CallExpr(val callee: String, val args: List<Expr>, override val line: Int) : Expr {
    override fun pretty(): String = "$callee(${args.joinToString(", ") { it.pretty() }})"
}

data class MethodCallExpr(
    val receiver: Expr,
    val method: String,
    val args: List<Expr>,
    override val line: Int
) : Expr {
    override fun pretty(): String = "${receiver.pretty()}.$method(${args.joinToString(", ") { it.pretty() }})"
}

data class ListLit(val elements: List<Expr>, override val line: Int) : Expr {
    override fun pretty(): String = "[${elements.joinToString(", ") { it.pretty() }}]"
}

data class TupleLit(val elements: List<Expr>, override val line: Int) : Expr {
    override fun pretty(): String = "(${elements.joinToString(", ") { it.pretty() }})"
}

data class DictLit(val entries: List<Pair<Expr, Expr>>, override val line: Int) : Expr {
    override fun pretty(): String = "{${entries.joinToString(", ") { "${it.first.pretty()}: ${it.second.pretty()}" }}}"
}

data class SetLit(val elements: List<Expr>, override val line: Int) : Expr {
    override fun pretty(): String = "{${elements.joinToString(", ") { it.pretty() }}}"
}

data class ListCompExpr(
    val elementExpr: Expr,
    val varName: String,
    val iterableExpr: Expr,
    val filterExpr: Expr?,
    override val line: Int
) : Expr {
    override fun pretty(): String = "[${elementExpr.pretty()} for $varName in ${iterableExpr.pretty()}]"
}

data class SliceExpr(
    val target: Expr,
    val start: Expr?,
    val end: Expr?,
    override val line: Int
) : Expr {
    override fun pretty(): String = "${target.pretty()}[${start?.pretty().orEmpty()}:${end?.pretty().orEmpty()}]"
}

data class NewArrayExpr(
    val elementType: String,
    val sizeExpr: Expr,
    val secondSizeExpr: Expr? = null,
    override val line: Int
) : Expr {
    override fun pretty(): String = if (secondSizeExpr != null) {
        "new $elementType[${sizeExpr.pretty()}][${secondSizeExpr.pretty()}]"
    } else {
        "new $elementType[${sizeExpr.pretty()}]"
    }
}

data class NewPrimitiveExpr(
    val typeName: String,
    val initExpr: Expr?,
    override val line: Int
) : Expr {
    override fun pretty(): String = "new $typeName(${initExpr?.pretty().orEmpty()})"
}

data class NewObjectExpr(
    val className: String,
    val args: List<Expr>,
    val isHeapAllocated: Boolean = true,
    override val line: Int
) : Expr {
    override fun pretty(): String = if (isHeapAllocated) {
        "new $className(${args.joinToString(", ") { it.pretty() }})"
    } else {
        "$className(${args.joinToString(", ") { it.pretty() }})"
    }
}

data class IndexExpr(val target: Expr, val index: Expr, override val line: Int) : Expr {
    override fun pretty(): String = "${target.pretty()}[${index.pretty()}]"
}

data class FieldAccessExpr(val target: Expr, val field: String, override val line: Int) : Expr {
    override fun pretty(): String = "${target.pretty()}.$field"
}

data class InputExpr(
    val prompt: Expr?,
    val parseMode: InputParseMode = InputParseMode.STRING,
    override val line: Int
) : Expr {
    override fun pretty(): String = when (parseMode) {
        InputParseMode.INT -> "input<int>()"
        InputParseMode.DOUBLE -> "input<double>()"
        InputParseMode.STRING -> "input(${prompt?.pretty().orEmpty()})"
    }
}

enum class InputParseMode {
    STRING,
    INT,
    DOUBLE
}
