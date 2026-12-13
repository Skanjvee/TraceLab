package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import com.example.engine.CodeLanguage
import com.example.ui.theme.SyntaxColors

class CodeSyntaxTransformation(
    private val language: CodeLanguage,
    private val colors: SyntaxColors,
    private val errorLines: Set<Int>,
    private val activeLine: Int? = null,
    private val activeSubExpression: String? = null
) : VisualTransformation {

    override fun filter(text: AnnotatedString): TransformedText {
        val highlighted = highlightCode(
            code = text.text,
            language = language,
            colors = colors,
            errorLines = errorLines,
            activeLine = activeLine,
            activeSubExpression = activeSubExpression
        )
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

private val pythonKeywords = setOf(
    "def", "class", "if", "elif", "else", "while", "for", "in", "return", "break", "continue",
    "pass", "and", "or", "not", "is", "True", "False", "None", "import", "from", "as", "self",
    "global", "try", "except", "finally", "raise"
)
private val pythonBuiltins = setOf(
    "print", "input", "len", "range", "int", "float", "str", "abs", "min", "max", "sum", "list", "dict", "set", "tuple", "id", "type"
)

private val cppKeywords = setOf(
    "if", "else", "switch", "case", "default", "while", "do", "for", "return", "break", "continue",
    "class", "struct", "public", "private", "protected", "using", "namespace", "new", "delete",
    "try", "catch", "throw", "true", "false", "nullptr", "NULL", "const", "static", "virtual", "override", "this"
)
private val cppTypes = setOf(
    "int", "double", "float", "bool", "char", "void", "string", "vector", "auto", "long", "short",
    "unsigned", "signed", "std", "cout", "cin", "endl"
)

private val javaKeywords = setOf(
    "public", "private", "protected", "static", "final", "class", "extends", "implements", "void",
    "if", "else", "switch", "case", "default", "while", "do", "for", "return", "break", "continue",
    "try", "catch", "finally", "throw", "throws", "new", "import", "package", "true", "false", "null", "this", "super"
)
private val javaTypes = setOf(
    "int", "double", "float", "boolean", "char", "long", "short", "byte", "String", "Scanner", "System", "Math", "ArrayList", "Exception"
)

fun highlightCode(
    code: String,
    language: CodeLanguage,
    colors: SyntaxColors,
    errorLines: Set<Int>,
    activeLine: Int? = null,
    activeSubExpression: String? = null
): AnnotatedString = buildAnnotatedString {
    append(code)

    val keywords = when (language) {
        CodeLanguage.PYTHON -> pythonKeywords
        CodeLanguage.CPP -> cppKeywords
        CodeLanguage.JAVA -> javaKeywords
    }
    val types = when (language) {
        CodeLanguage.PYTHON -> pythonBuiltins
        CodeLanguage.CPP -> cppTypes
        CodeLanguage.JAVA -> javaTypes
    }

    // Syntax token pass
    var i = 0
    val n = code.length
    while (i < n) {
        val c = code[i]
        val next = code.getOrNull(i + 1)

        if (c == '#') {
            val start = i
            while (i < n && code[i] != '\n') i++
            addStyle(
                SpanStyle(
                    color = if (language == CodeLanguage.PYTHON) colors.comment else colors.keyword,
                    fontStyle = if (language == CodeLanguage.PYTHON) FontStyle.Italic else FontStyle.Normal
                ),
                start,
                i
            )
            continue
        }

        if (language != CodeLanguage.PYTHON && c == '/' && next == '/') {
            val start = i
            while (i < n && code[i] != '\n') i++
            addStyle(SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic), start, i)
            continue
        }

        if (language != CodeLanguage.PYTHON && c == '/' && next == '*') {
            val start = i
            i += 2
            while (i + 1 < n && !(code[i] == '*' && code[i + 1] == '/')) i++
            i = (i + 2).coerceAtMost(n)
            addStyle(SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic), start, i)
            continue
        }

        if (c == '"' || c == '\'') {
            val quote = c
            val start = i
            i++
            while (i < n && code[i] != '\n') {
                if (code[i] == '\\' && i + 1 < n) {
                    i += 2
                    continue
                }
                if (code[i] == quote) {
                    i++
                    break
                }
                i++
            }
            addStyle(SpanStyle(color = colors.stringLit), start, i)
            continue
        }

        if (c.isDigit()) {
            val start = i
            while (i < n && (code[i].isDigit() || code[i] == '.')) i++
            addStyle(SpanStyle(color = colors.numberLit, fontWeight = FontWeight.Medium), start, i)
            continue
        }

        if (c.isLetter() || c == '_') {
            val start = i
            while (i < n && (code[i].isLetterOrDigit() || code[i] == '_')) i++
            val word = code.substring(start, i)
            val followedByParen = code.getOrNull(i) == '('
            val style: SpanStyle? = when {
                word in keywords -> SpanStyle(color = colors.keyword, fontWeight = FontWeight.SemiBold)
                word in types -> SpanStyle(color = colors.typeName, fontWeight = FontWeight.Medium)
                followedByParen -> SpanStyle(color = colors.functionCall, fontWeight = FontWeight.Medium)
                else -> null
            }
            if (style != null) addStyle(style, start, i)
            continue
        }

        if (c in "+-*/%=<>!&|:") {
            addStyle(SpanStyle(color = colors.operator), i, i + 1)
        }
        i++
    }

    // Error underline pass + Jeliot 3 sub-expression token highlight pass
    if (errorLines.isNotEmpty() || (activeLine != null && !activeSubExpression.isNullOrBlank())) {
        var offset = 0
        code.lines().forEachIndexed { idx, line ->
            val lineNum = idx + 1
            if (lineNum in errorLines && line.isNotBlank()) {
                val firstNonSpace = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
                addStyle(
                    SpanStyle(
                        textDecoration = TextDecoration.Underline,
                        background = colors.errorLineBg
                    ),
                    offset + firstNonSpace,
                    offset + line.length
                )
            }

            // Jeliot 3 Sub-expression Token Highlight on the active line
            if (lineNum == activeLine && !activeSubExpression.isNullOrBlank() && line.isNotBlank()) {
                val matchRange = findSubExpressionRangeInLine(line, activeSubExpression)
                if (matchRange != null) {
                    addStyle(
                        SpanStyle(
                            background = colors.subExprBg,
                            color = colors.subExprText,
                            fontWeight = FontWeight.Bold
                        ),
                        offset + matchRange.first,
                        offset + matchRange.last + 1
                    )
                }
            }
            offset += line.length + 1
        }
    }
}

/**
 * Matches the active evaluated sub-expression or token inside the executing source line.
 * Handles exact matches (e.g., "*ptr", "a + b"), stripped parens, function callee prefixes,
 * and LHS target tokens when the RHS already resolved to runtime values.
 */
private fun findSubExpressionRangeInLine(line: String, rawSubExpr: String): IntRange? {
    val trimmed = rawSubExpr.trim()
    if (trimmed.isEmpty()) return null

    // 1. Direct substring match (e.g. "*ptr", "x + y", "a < b", "nums[j]")
    val directIdx = line.indexOf(trimmed)
    if (directIdx >= 0) {
        return directIdx until (directIdx + trimmed.length)
    }

    // 2. Strip outer parentheses if pretty-printed like "(a + b)"
    val unparen = trimmed.removePrefix("(").removeSuffix(")").trim()
    if (unparen.isNotEmpty()) {
        val idx = line.indexOf(unparen)
        if (idx >= 0) return idx until (idx + unparen.length)
    }

    // 3. Whitespace-flexible token match (e.g. "a+b" vs "a + b")
    val compactSub = unparen.filterNot { it.isWhitespace() }
    if (compactSub.isNotEmpty()) {
        val nonWsIndices = mutableListOf<Int>()
        val compactLine = buildString {
            line.forEachIndexed { idx, ch ->
                if (!ch.isWhitespace()) {
                    append(ch)
                    nonWsIndices.add(idx)
                }
            }
        }
        val compactMatch = compactLine.indexOf(compactSub)
        if (compactMatch >= 0 && compactMatch + compactSub.length - 1 < nonWsIndices.size) {
            val start = nonWsIndices[compactMatch]
            val end = nonWsIndices[compactMatch + compactSub.length - 1]
            return start..end
        }
    }

    // 4. Function call name or LHS target fallback (e.g. "swapRefs(10, 25)" -> "swapRefs", "*ptr = 42" -> "*ptr")
    val candidate = when {
        '(' in trimmed -> trimmed.substringBefore('(').trim()
        '=' in trimmed -> trimmed.substringBefore('=').trim()
        else -> trimmed.split(' ').firstOrNull().orEmpty()
    }
    if (candidate.isNotEmpty()) {
        val idx = line.indexOf(candidate)
        if (idx >= 0) return idx until (idx + candidate.length)
    }

    return null
}
