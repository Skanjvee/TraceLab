package com.example.engine

enum class DiagnosticSeverity {
    ERROR,
    WARNING
}

data class CodeDiagnostic(
    val line: Int,
    val column: Int = 1,
    val message: String,
    val hint: String? = null,
    val severity: DiagnosticSeverity = DiagnosticSeverity.ERROR
)

class ParseException(
    val line: Int,
    val column: Int,
    override val message: String,
    val hint: String? = null
) : RuntimeException(message)

object RealtimeAnalyzer {
    fun analyze(code: String, language: CodeLanguage): List<CodeDiagnostic> {
        val diagnostics = mutableListOf<CodeDiagnostic>()
        if (code.isBlank()) {
            return listOf(
                CodeDiagnostic(
                    line = 1,
                    column = 1,
                    message = "Editor is empty",
                    hint = "Write some ${language.displayName} code or load an example.",
                    severity = DiagnosticSeverity.WARNING
                )
            )
        }

        // 1. Fast lexical & structural checks (balanced delimiters, unterminated strings, indentation)
        checkDelimitersAndStrings(code, language, diagnostics)

        if (language == CodeLanguage.PYTHON) {
            checkPythonQuickRules(code, diagnostics)
        } else {
            checkCLikeQuickRules(code, language, diagnostics)
        }

        // 2. Full real parser verification
        try {
            when (language) {
                CodeLanguage.PYTHON -> PythonParser(PythonTokenizer(code).tokenize()).parseProgram()
                CodeLanguage.CPP -> CLikeParser(CLikeTokenizer(code).tokenize(), CodeLanguage.CPP).parseProgram()
                CodeLanguage.JAVA -> CLikeParser(CLikeTokenizer(code).tokenize(), CodeLanguage.JAVA).parseProgram()
            }
        } catch (e: ParseException) {
            val alreadyOnLine = diagnostics.any { it.line == e.line && it.severity == DiagnosticSeverity.ERROR }
            if (!alreadyOnLine) {
                diagnostics.add(
                    CodeDiagnostic(
                        line = e.line.coerceAtLeast(1),
                        column = e.column.coerceAtLeast(1),
                        message = e.message,
                        hint = e.hint,
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        } catch (e: Exception) {
            diagnostics.add(
                CodeDiagnostic(
                    line = 1,
                    column = 1,
                    message = e.message ?: "Syntax error",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        }

        return diagnostics.sortedWith(compareBy<CodeDiagnostic> { it.severity.ordinal }.thenBy { it.line })
    }

    private fun checkDelimitersAndStrings(
        code: String,
        language: CodeLanguage,
        out: MutableList<CodeDiagnostic>
    ) {
        val stack = ArrayDeque<Triple<Char, Int, Int>>() // char, line, col
        val lines = code.lines()
        var inBlockComment = false

        lines.forEachIndexed { idx, rawLine ->
            val lineNum = idx + 1
            var i = 0
            var inSingle = false
            var inDouble = false
            while (i < rawLine.length) {
                val c = rawLine[i]
                val next = rawLine.getOrNull(i + 1)

                if (inBlockComment) {
                    if (c == '*' && next == '/') {
                        inBlockComment = false
                        i += 2
                        continue
                    }
                    i++
                    continue
                }

                if (!inSingle && !inDouble) {
                    if (language == CodeLanguage.PYTHON && c == '#') break
                    if (language != CodeLanguage.PYTHON && c == '/' && next == '/') break
                    if (language != CodeLanguage.PYTHON && c == '/' && next == '*') {
                        inBlockComment = true
                        i += 2
                        continue
                    }
                }

                if (c == '\\' && (inSingle || inDouble)) {
                    i += 2
                    continue
                }

                if (c == '"' && !inSingle) {
                    inDouble = !inDouble
                } else if (c == '\'' && !inDouble) {
                    inSingle = !inSingle
                } else if (!inSingle && !inDouble) {
                    when (c) {
                        '(', '[', '{' -> stack.addLast(Triple(c, lineNum, i + 1))
                        ')', ']', '}' -> {
                            val expectedOpen = when (c) {
                                ')' -> '('
                                ']' -> '['
                                else -> '{'
                            }
                            if (stack.isEmpty()) {
                                out.add(
                                    CodeDiagnostic(
                                        line = lineNum,
                                        column = i + 1,
                                        message = "Unmatched closing '$c'",
                                        hint = "Remove extra '$c' or add matching '$expectedOpen'.",
                                        severity = DiagnosticSeverity.ERROR
                                    )
                                )
                            } else {
                                val top = stack.removeLast()
                                if (top.first != expectedOpen) {
                                    out.add(
                                        CodeDiagnostic(
                                            line = lineNum,
                                            column = i + 1,
                                            message = "Mismatched '$c' (opened '${top.first}' on line ${top.second})",
                                            hint = "Close '${top.first}' before using '$c'.",
                                            severity = DiagnosticSeverity.ERROR
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
                i++
            }

            if (inDouble || inSingle) {
                val quote = if (inDouble) "\"" else "'"
                out.add(
                    CodeDiagnostic(
                        line = lineNum,
                        column = rawLine.length.coerceAtLeast(1),
                        message = "Unterminated string literal ($quote)",
                        hint = "Add a closing $quote before the end of the line.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }

        if (inBlockComment) {
            out.add(
                CodeDiagnostic(
                    line = lines.size,
                    column = 1,
                    message = "Unterminated block comment '/*'",
                    hint = "Close the comment with '*/'.",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        }

        while (stack.isNotEmpty()) {
            val (open, lineNum, col) = stack.removeLast()
            val close = when (open) {
                '(' -> ')'
                '[' -> ']'
                else -> '}'
            }
            out.add(
                CodeDiagnostic(
                    line = lineNum,
                    column = col,
                    message = "Unclosed '$open'",
                    hint = "Add a matching '$close'.",
                    severity = DiagnosticSeverity.ERROR
                )
            )
        }
    }

    private fun checkPythonQuickRules(code: String, out: MutableList<CodeDiagnostic>) {
        val blockStarters = listOf("def ", "if ", "elif ", "else", "while ", "for ", "class ")
        code.lines().forEachIndexed { idx, line ->
            val trimmed = line.substringBefore('#').trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            val lineNum = idx + 1

            if (line.startsWith("\t") && code.contains("    ")) {
                if (out.none { it.message.contains("Mixed tabs") }) {
                    out.add(
                        CodeDiagnostic(
                            line = lineNum,
                            column = 1,
                            message = "Mixed tabs and spaces in indentation",
                            hint = "Use 4 spaces consistently for Python blocks.",
                            severity = DiagnosticSeverity.WARNING
                        )
                    )
                }
            }

            val startsBlock = blockStarters.any { kw ->
                trimmed.startsWith(kw) || trimmed == "else"
            }
            if (startsBlock && !trimmed.endsWith(":")) {
                out.add(
                    CodeDiagnostic(
                        line = lineNum,
                        column = trimmed.length,
                        message = "Expected ':' at end of block header",
                        hint = "Add ':' at the end of line $lineNum.",
                        severity = DiagnosticSeverity.ERROR
                    )
                )
            }
        }
    }

    private fun checkCLikeQuickRules(
        code: String,
        language: CodeLanguage,
        out: MutableList<CodeDiagnostic>
    ) {
        if (!code.contains("main(") && !code.contains("main (")) {
            out.add(
                CodeDiagnostic(
                    line = 1,
                    column = 1,
                    message = "No main() entry point found",
                    hint = if (language == CodeLanguage.CPP) {
                        "Define int main() { ... } to execute your C++ program."
                    } else {
                        "Define public static void main(String[] args) { ... }."
                    },
                    severity = DiagnosticSeverity.WARNING
                )
            )
        }
    }
}
