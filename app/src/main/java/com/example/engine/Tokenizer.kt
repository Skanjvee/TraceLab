package com.example.engine

enum class TokenType {
    IDENT,
    INT,
    DOUBLE,
    STRING,
    FSTRING,
    SYMBOL,
    NEWLINE,
    INDENT,
    DEDENT,
    EOF
}

data class Token(
    val type: TokenType,
    val lexeme: String,
    val line: Int,
    val column: Int
)

class PythonTokenizer(private val source: String) {
    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        val indentStack = ArrayDeque<Int>()
        indentStack.addLast(0)

        val lines = source.lines()
        var parenDepth = 0

        for (lineIdx in lines.indices) {
            val rawLine = lines[lineIdx]
            val lineNum = lineIdx + 1

            // Skip blank or comment-only lines outside multiline expressions
            val stripped = rawLine.trim()
            if (stripped.isEmpty() || stripped.startsWith("#")) {
                continue
            }

            // Compute leading indentation if not inside parentheses
            var pos = 0
            if (parenDepth == 0) {
                var indent = 0
                while (pos < rawLine.length && (rawLine[pos] == ' ' || rawLine[pos] == '\t')) {
                    indent += if (rawLine[pos] == '\t') 4 else 1
                    pos++
                }
                val currentIndent = indentStack.last()
                if (indent > currentIndent) {
                    indentStack.addLast(indent)
                    tokens.add(Token(TokenType.INDENT, "", lineNum, pos + 1))
                } else if (indent < currentIndent) {
                    while (indentStack.size > 1 && indent < indentStack.last()) {
                        indentStack.removeLast()
                        tokens.add(Token(TokenType.DEDENT, "", lineNum, pos + 1))
                    }
                    if (indent != indentStack.last()) {
                        throw ParseException(
                            line = lineNum,
                            column = pos + 1,
                            message = "Inconsistent indentation level",
                            hint = "Align indentation with an outer block (usually multiples of 4 spaces)."
                        )
                    }
                }
            }

            while (pos < rawLine.length) {
                val c = rawLine[pos]
                if (c == ' ' || c == '\t' || c == '\r') {
                    pos++
                    continue
                }
                if (c == '#') break

                val col = pos + 1

                // f-string: f"..." or f'...'
                if ((c == 'f' || c == 'F') && pos + 1 < rawLine.length &&
                    (rawLine[pos + 1] == '"' || rawLine[pos + 1] == '\'')
                ) {
                    val quote = rawLine[pos + 1]
                    pos += 2
                    val sb = StringBuilder()
                    var closed = false
                    while (pos < rawLine.length) {
                        val ch = rawLine[pos]
                        if (ch == '\\' && pos + 1 < rawLine.length) {
                            sb.append(unescapeChar(rawLine[pos + 1]))
                            pos += 2
                        } else if (ch == quote) {
                            pos++
                            closed = true
                            break
                        } else {
                            sb.append(ch)
                            pos++
                        }
                    }
                    if (!closed) {
                        throw ParseException(lineNum, col, "Unterminated f-string literal", "Close with $quote")
                    }
                    tokens.add(Token(TokenType.FSTRING, sb.toString(), lineNum, col))
                    continue
                }

                // String literal
                if (c == '"' || c == '\'') {
                    val quote = c
                    pos++
                    val sb = StringBuilder()
                    var closed = false
                    while (pos < rawLine.length) {
                        val ch = rawLine[pos]
                        if (ch == '\\' && pos + 1 < rawLine.length) {
                            sb.append(unescapeChar(rawLine[pos + 1]))
                            pos += 2
                        } else if (ch == quote) {
                            pos++
                            closed = true
                            break
                        } else {
                            sb.append(ch)
                            pos++
                        }
                    }
                    if (!closed) {
                        throw ParseException(lineNum, col, "Unterminated string literal", "Add closing $quote")
                    }
                    tokens.add(Token(TokenType.STRING, sb.toString(), lineNum, col))
                    continue
                }

                // Number
                if (c.isDigit()) {
                    val start = pos
                    var isDouble = false
                    while (pos < rawLine.length && rawLine[pos].isDigit()) pos++
                    if (pos < rawLine.length && rawLine[pos] == '.' &&
                        pos + 1 < rawLine.length && rawLine[pos + 1].isDigit()
                    ) {
                        isDouble = true
                        pos++
                        while (pos < rawLine.length && rawLine[pos].isDigit()) pos++
                    }
                    val lex = rawLine.substring(start, pos)
                    tokens.add(Token(if (isDouble) TokenType.DOUBLE else TokenType.INT, lex, lineNum, col))
                    continue
                }

                // Identifier / keyword
                if (c.isLetter() || c == '_') {
                    val start = pos
                    while (pos < rawLine.length && (rawLine[pos].isLetterOrDigit() || rawLine[pos] == '_')) {
                        pos++
                    }
                    tokens.add(Token(TokenType.IDENT, rawLine.substring(start, pos), lineNum, col))
                    continue
                }

                // Multi-char operators
                val twoChar = if (pos + 1 < rawLine.length) rawLine.substring(pos, pos + 2) else ""
                if (twoChar in setOf("==", "!=", "<=", ">=", "+=", "-=", "*=", "/=", "%=", "//", "**", "->")) {
                    tokens.add(Token(TokenType.SYMBOL, twoChar, lineNum, col))
                    pos += 2
                    continue
                }

                // Single char symbols
                if (c == '(' || c == '[' || c == '{') parenDepth++
                if (c == ')' || c == ']' || c == '}') parenDepth = (parenDepth - 1).coerceAtLeast(0)
                tokens.add(Token(TokenType.SYMBOL, c.toString(), lineNum, col))
                pos++
            }

            if (parenDepth == 0) {
                tokens.add(Token(TokenType.NEWLINE, "\\n", lineNum, rawLine.length + 1))
            }
        }

        val lastLine = lines.size.coerceAtLeast(1)
        while (indentStack.size > 1) {
            indentStack.removeLast()
            tokens.add(Token(TokenType.DEDENT, "", lastLine, 1))
        }
        tokens.add(Token(TokenType.EOF, "", lastLine, 1))
        return tokens
    }
}

class CLikeTokenizer(private val source: String) {
    fun tokenize(): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        var line = 1
        var col = 1
        val n = source.length

        while (i < n) {
            val c = source[i]

            if (c == '\n') {
                line++
                col = 1
                i++
                continue
            }
            if (c == ' ' || c == '\t' || c == '\r') {
                col++
                i++
                continue
            }

            // Preprocessor directive (#include, #define, etc.)
            if (c == '#') {
                while (i < n && source[i] != '\n') i++
                continue
            }

            // Single-line comment
            if (c == '/' && i + 1 < n && source[i + 1] == '/') {
                while (i < n && source[i] != '\n') i++
                continue
            }

            // Multi-line comment
            if (c == '/' && i + 1 < n && source[i + 1] == '*') {
                i += 2
                col += 2
                var closed = false
                while (i + 1 < n) {
                    if (source[i] == '*' && source[i + 1] == '/') {
                        i += 2
                        col += 2
                        closed = true
                        break
                    }
                    if (source[i] == '\n') {
                        line++
                        col = 1
                    } else {
                        col++
                    }
                    i++
                }
                if (!closed) {
                    throw ParseException(line, col, "Unterminated block comment", "Close comment with */")
                }
                continue
            }

            val startCol = col

            // String or char literal
            if (c == '"' || c == '\'') {
                val quote = c
                val startLine = line
                i++
                col++
                val sb = StringBuilder()
                var closed = false
                while (i < n) {
                    val ch = source[i]
                    if (ch == '\n') break
                    if (ch == '\\' && i + 1 < n) {
                        sb.append(unescapeChar(source[i + 1]))
                        i += 2
                        col += 2
                    } else if (ch == quote) {
                        i++
                        col++
                        closed = true
                        break
                    } else {
                        sb.append(ch)
                        i++
                        col++
                    }
                }
                if (!closed) {
                    throw ParseException(startLine, startCol, "Unterminated literal", "Add closing $quote")
                }
                tokens.add(Token(TokenType.STRING, sb.toString(), startLine, startCol))
                continue
            }

            // Numbers
            if (c.isDigit()) {
                val start = i
                var isDouble = false
                while (i < n && source[i].isDigit()) {
                    i++
                    col++
                }
                if (i < n && source[i] == '.' && i + 1 < n && source[i + 1].isDigit()) {
                    isDouble = true
                    i++
                    col++
                    while (i < n && source[i].isDigit()) {
                        i++
                        col++
                    }
                }
                // Optional trailing f/F/d/D/L
                if (i < n && source[i] in setOf('f', 'F', 'd', 'D', 'l', 'L')) {
                    if (source[i] in setOf('f', 'F', 'd', 'D')) isDouble = true
                    i++
                    col++
                }
                val rawNum = source.substring(start, i).trimEnd('f', 'F', 'd', 'D', 'l', 'L')
                tokens.add(Token(if (isDouble) TokenType.DOUBLE else TokenType.INT, rawNum, line, startCol))
                continue
            }

            // Identifiers
            if (c.isLetter() || c == '_') {
                val start = i
                while (i < n && (source[i].isLetterOrDigit() || source[i] == '_')) {
                    i++
                    col++
                }
                tokens.add(Token(TokenType.IDENT, source.substring(start, i), line, startCol))
                continue
            }

            // Two-character symbols
            val two = if (i + 1 < n) source.substring(i, i + 2) else ""
            if (two in setOf(
                    "==", "!=", "<=", ">=", "&&", "||", "++", "--",
                    "+=", "-=", "*=", "/=", "%=", "<<", ">>", "::", "->"
                )
            ) {
                tokens.add(Token(TokenType.SYMBOL, two, line, startCol))
                i += 2
                col += 2
                continue
            }

            tokens.add(Token(TokenType.SYMBOL, c.toString(), line, startCol))
            i++
            col++
        }

        tokens.add(Token(TokenType.EOF, "", line, col))
        return tokens
    }
}

private fun unescapeChar(ch: Char): Char = when (ch) {
    'n' -> '\n'
    't' -> '\t'
    'r' -> '\r'
    '\\' -> '\\'
    '"' -> '"'
    '\'' -> '\''
    else -> ch
}
