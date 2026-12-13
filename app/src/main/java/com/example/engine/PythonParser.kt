package com.example.engine

class PythonParser(private val tokens: List<Token>) {
    private var idx = 0

    fun parseProgram(): Program {
        val classes = mutableListOf<ClassDecl>()
        val functions = mutableListOf<FuncDecl>()
        val stmts = mutableListOf<Stmt>()

        skipNewlines()
        while (!isAtEnd()) {
            when {
                checkIdent("def") -> functions.add(parseFuncDecl())
                checkIdent("class") -> classes.add(parseClassDecl())
                else -> stmts.add(parseStmt())
            }
            skipNewlines()
        }
        return Program(
            language = CodeLanguage.PYTHON,
            classes = classes,
            functions = functions,
            topLevelStmts = stmts
        )
    }

    private fun parseClassDecl(): ClassDecl {
        val start = advance() // 'class'
        val nameTok = expectIdent("Expected class name")
        var superClass: String? = null
        if (matchSymbol("(")) {
            if (peek().type == TokenType.IDENT) {
                superClass = advance().lexeme
            }
            while (!isAtEnd() && !checkSymbol(")")) advance()
            expectSymbol(")", "Expected ')' after base class")
        }
        expectSymbol(":", "Expected ':' after class header")
        expectNewline()
        expect(TokenType.INDENT, "Expected indented class body")

        val constructors = mutableListOf<FuncDecl>()
        val methods = mutableListOf<FuncDecl>()
        val fields = mutableListOf<FieldDecl>()

        skipNewlines()
        while (!isAtEnd() && !check(TokenType.DEDENT)) {
            if (checkIdent("def")) {
                val fn = parseFuncDecl()
                if (fn.name == "__init__") {
                    constructors.add(fn.copy(isConstructor = true))
                } else {
                    methods.add(fn)
                }
            } else if (checkIdent("pass")) {
                advance()
                skipNewlines()
            } else {
                val fieldName = expectIdent("Expected method or field in class body")
                expectSymbol("=", "Expected '=' for class field")
                val init = parseExpr()
                fields.add(FieldDecl(fieldName.lexeme, null, init, isStatic = true, line = fieldName.line))
                skipNewlines()
            }
            skipNewlines()
        }
        match(TokenType.DEDENT)
        return ClassDecl(
            name = nameTok.lexeme,
            superClass = superClass,
            fields = fields,
            constructors = constructors,
            methods = methods,
            line = start.line
        )
    }

    private fun parseFuncDecl(): FuncDecl {
        val start = advance() // 'def'
        val nameTok = expectIdent("Expected function name")
        expectSymbol("(", "Expected '(' after function name")
        val params = mutableListOf<Param>()
        if (!checkSymbol(")")) {
            do {
                if (checkSymbol(")")) break
                val pName = expectIdent("Expected parameter name")
                var pType: String? = null
                if (matchSymbol(":")) {
                    pType = expectIdent("Expected type annotation").lexeme
                }
                // Optional default value skip (stored later if needed)
                if (matchSymbol("=")) {
                    parseExpr()
                }
                params.add(Param(pName.lexeme, pType))
            } while (matchSymbol(","))
        }
        expectSymbol(")", "Expected ')' after parameters")
        var retType: String? = null
        if (matchSymbol("->")) {
            retType = expectIdent("Expected return type").lexeme
        }
        expectSymbol(":", "Expected ':' after function signature")
        val body = parseBlock()
        return FuncDecl(
            name = nameTok.lexeme,
            params = params,
            body = body,
            returnType = retType,
            line = start.line
        )
    }

    private fun parseBlock(): List<Stmt> {
        expectNewline()
        expect(TokenType.INDENT, "Expected indented block")
        val stmts = mutableListOf<Stmt>()
        skipNewlines()
        while (!isAtEnd() && !check(TokenType.DEDENT)) {
            stmts.add(parseStmt())
            skipNewlines()
        }
        match(TokenType.DEDENT)
        return stmts
    }

    private fun parseStmt(): Stmt {
        val tok = peek()
        return when {
            checkIdent("if") -> parseIfStmt()
            checkIdent("while") -> parseWhileStmt()
            checkIdent("for") -> parseForStmt()
            checkIdent("try") -> parseTryStmt()
            checkIdent("raise") -> {
                advance()
                val ex = if (!check(TokenType.NEWLINE) && !check(TokenType.EOF) && !check(TokenType.DEDENT)) {
                    parseExpr()
                } else null
                consumeLineEnd()
                ThrowStmt(ex, tok.line)
            }
            checkIdent("global") -> {
                advance()
                val names = mutableListOf<String>()
                do {
                    names.add(expectIdent("Expected variable name after 'global'").lexeme)
                } while (matchSymbol(","))
                consumeLineEnd()
                GlobalDeclStmt(names, tok.line)
            }
            checkIdent("return") -> {
                advance()
                val value = if (!check(TokenType.NEWLINE) && !check(TokenType.EOF) && !check(TokenType.DEDENT)) {
                    parseExpr()
                } else null
                consumeLineEnd()
                ReturnStmt(value, tok.line)
            }
            checkIdent("break") -> {
                advance()
                consumeLineEnd()
                BreakStmt(tok.line)
            }
            checkIdent("continue") -> {
                advance()
                consumeLineEnd()
                ContinueStmt(tok.line)
            }
            checkIdent("pass") -> {
                advance()
                consumeLineEnd()
                ExprStmt(NullLit(tok.line), tok.line)
            }
            checkIdent("print") && peekNext().type == TokenType.SYMBOL && peekNext().lexeme == "(" -> {
                advance()
                expectSymbol("(", "Expected '(' after print")
                val args = mutableListOf<Expr>()
                if (!checkSymbol(")")) {
                    do {
                        if (checkSymbol(")")) break
                        args.add(parseExpr())
                    } while (matchSymbol(","))
                }
                expectSymbol(")", "Expected ')' after print arguments")
                consumeLineEnd()
                PrintStmt(args = args, appendNewline = true, separator = " ", line = tok.line)
            }
            else -> parseAssignOrExprStmt()
        }
    }

    private fun parseTryStmt(): TryCatchStmt {
        val start = advance() // 'try'
        expectSymbol(":", "Expected ':' after try")
        val tryBody = parseBlock()
        skipNewlines()
        var catchType: String? = null
        var catchVar: String? = null
        var catchBody: List<Stmt> = emptyList()
        var finallyBody: List<Stmt> = emptyList()

        if (matchIdent("except")) {
            if (!checkSymbol(":")) {
                catchType = expectIdent("Expected exception type").lexeme
                if (matchIdent("as")) {
                    catchVar = expectIdent("Expected exception variable name").lexeme
                }
            }
            expectSymbol(":", "Expected ':' after except")
            catchBody = parseBlock()
            skipNewlines()
        }
        if (matchIdent("finally")) {
            expectSymbol(":", "Expected ':' after finally")
            finallyBody = parseBlock()
        }
        return TryCatchStmt(tryBody, catchVar, catchType, catchBody, finallyBody, start.line)
    }

    private fun parseIfStmt(): IfStmt {
        val start = advance() // 'if' or 'elif'
        val cond = parseExpr()
        expectSymbol(":", "Expected ':' after if condition")
        val thenBranch = parseBlock()
        skipNewlines()
        val elseBranch = when {
            checkIdent("elif") -> listOf(parseIfStmt())
            checkIdent("else") -> {
                advance()
                expectSymbol(":", "Expected ':' after else")
                parseBlock()
            }
            else -> emptyList()
        }
        return IfStmt(cond, thenBranch, elseBranch, start.line)
    }

    private fun parseWhileStmt(): WhileStmt {
        val start = advance()
        val cond = parseExpr()
        expectSymbol(":", "Expected ':' after while condition")
        val body = parseBlock()
        return WhileStmt(cond, body, start.line)
    }

    private fun parseForStmt(): ForRangeStmt {
        val start = advance()
        val varName = expectIdent("Expected loop variable after 'for'").lexeme
        if (!matchIdent("in")) {
            throw ParseException(peek().line, peek().column, "Expected 'in' in for loop", "Use syntax: for i in range(n):")
        }
        val iterable = parseExpr()
        expectSymbol(":", "Expected ':' after for header")
        val body = parseBlock()
        return ForRangeStmt(varName, iterable, body, start.line)
    }

    private fun parseAssignOrExprStmt(): Stmt {
        val startLine = peek().line
        val expr = parseExpr()

        // Tuple unpacking: a, b = b, a or nums[j], nums[j+1] = nums[j+1], nums[j]
        if ((expr is VarExpr || expr is IndexExpr || expr is FieldAccessExpr) && checkSymbol(",")) {
            val targets = mutableListOf<Expr>(expr)
            while (matchSymbol(",")) {
                targets.add(parseExpr())
            }
            expectSymbol("=", "Expected '=' in unpacking assignment")
            val values = mutableListOf(parseExpr())
            while (matchSymbol(",")) {
                values.add(parseExpr())
            }
            consumeLineEnd()
            return TupleUnpackAssignStmt(targets, values, startLine)
        }

        val assignOps = setOf("=", "+=", "-=", "*=", "/=", "%=")
        if (peek().type == TokenType.SYMBOL && peek().lexeme in assignOps) {
            val op = advance().lexeme
            val rhs = parseExpr()
            consumeLineEnd()
            return when (expr) {
                is VarExpr -> AssignStmt(expr.name, op, rhs, startLine)
                is IndexExpr -> IndexAssignStmt(expr.target, expr.index, op, rhs, startLine)
                is FieldAccessExpr -> FieldAssignStmt(expr.target, expr.field, op, rhs, startLine)
                else -> throw ParseException(startLine, 1, "Invalid assignment target", "Assign to a variable, index, or attribute.")
            }
        }
        consumeLineEnd()
        return ExprStmt(expr, startLine)
    }

    // Expressions
    private fun parseExpr(): Expr = parseOr()

    private fun parseOr(): Expr {
        var left = parseAnd()
        while (matchIdent("or")) {
            val right = parseAnd()
            left = BinaryExpr(left, "or", right, left.line)
        }
        return left
    }

    private fun parseAnd(): Expr {
        var left = parseNot()
        while (matchIdent("and")) {
            val right = parseNot()
            left = BinaryExpr(left, "and", right, left.line)
        }
        return left
    }

    private fun parseNot(): Expr {
        if (checkIdent("not")) {
            val tok = advance()
            return UnaryExpr("not", parseNot(), tok.line)
        }
        return parseComparison()
    }

    private fun parseComparison(): Expr {
        var left = parseAdditive()
        val ops = setOf("==", "!=", "<", "<=", ">", ">=")
        while (true) {
            when {
                peek().type == TokenType.SYMBOL && peek().lexeme in ops -> {
                    val op = advance().lexeme
                    left = BinaryExpr(left, op, parseAdditive(), left.line)
                }
                matchIdent("in") -> {
                    left = BinaryExpr(left, "in", parseAdditive(), left.line)
                }
                checkIdent("not") && peekNext().lexeme == "in" -> {
                    advance(); advance()
                    left = BinaryExpr(left, "not in", parseAdditive(), left.line)
                }
                matchIdent("is") -> {
                    val op = if (matchIdent("not")) "is not" else "is"
                    left = BinaryExpr(left, op, parseAdditive(), left.line)
                }
                else -> break
            }
        }
        return left
    }

    private fun parseAdditive(): Expr {
        var left = parseMultiplicative()
        while (peek().type == TokenType.SYMBOL && (peek().lexeme == "+" || peek().lexeme == "-")) {
            val op = advance().lexeme
            left = BinaryExpr(left, op, parseMultiplicative(), left.line)
        }
        return left
    }

    private fun parseMultiplicative(): Expr {
        var left = parsePower()
        while (peek().type == TokenType.SYMBOL && peek().lexeme in setOf("*", "/", "//", "%")) {
            val op = advance().lexeme
            left = BinaryExpr(left, op, parsePower(), left.line)
        }
        return left
    }

    private fun parsePower(): Expr {
        var left = parseUnary()
        if (matchSymbol("**")) {
            left = BinaryExpr(left, "**", parsePower(), left.line)
        }
        return left
    }

    private fun parseUnary(): Expr {
        if (peek().type == TokenType.SYMBOL && (peek().lexeme == "-" || peek().lexeme == "+")) {
            val tok = advance()
            return UnaryExpr(tok.lexeme, parseUnary(), tok.line)
        }
        return parsePostfix()
    }

    private fun parsePostfix(): Expr {
        var expr = parsePrimary()
        while (true) {
            when {
                matchSymbol("[") -> {
                    // Check slicing: a[start:end], a[:end], a[start:]
                    if (checkSymbol(":")) {
                        advance()
                        val endExpr = if (!checkSymbol("]")) parseExpr() else null
                        expectSymbol("]", "Expected ']' after slice")
                        expr = SliceExpr(expr, null, endExpr, expr.line)
                    } else {
                        val first = parseExpr()
                        if (matchSymbol(":")) {
                            val endExpr = if (!checkSymbol("]")) parseExpr() else null
                            expectSymbol("]", "Expected ']' after slice")
                            expr = SliceExpr(expr, first, endExpr, expr.line)
                        } else {
                            expectSymbol("]", "Expected ']' after index")
                            expr = IndexExpr(expr, first, expr.line)
                        }
                    }
                }
                matchSymbol(".") -> {
                    val member = expectIdent("Expected attribute or method name after '.'").lexeme
                    if (matchSymbol("(")) {
                        val args = mutableListOf<Expr>()
                        if (!checkSymbol(")")) {
                            do {
                                if (checkSymbol(")")) break
                                args.add(parseExpr())
                            } while (matchSymbol(","))
                        }
                        expectSymbol(")", "Expected ')' after method arguments")
                        expr = MethodCallExpr(expr, member, args, expr.line)
                    } else {
                        expr = FieldAccessExpr(expr, member, expr.line)
                    }
                }
                else -> break
            }
        }
        return expr
    }

    private fun parsePrimary(): Expr {
        val tok = peek()
        return when (tok.type) {
            TokenType.INT -> {
                advance()
                IntLit(tok.lexeme.toLongOrNull() ?: 0L, tok.line)
            }
            TokenType.DOUBLE -> {
                advance()
                DoubleLit(tok.lexeme.toDoubleOrNull() ?: 0.0, tok.line)
            }
            TokenType.STRING -> {
                advance()
                StringLit(tok.lexeme, isFString = false, line = tok.line)
            }
            TokenType.FSTRING -> {
                advance()
                StringLit(tok.lexeme, isFString = true, line = tok.line)
            }
            TokenType.IDENT -> {
                advance()
                when (tok.lexeme) {
                    "True" -> BoolLit(true, tok.line)
                    "False" -> BoolLit(false, tok.line)
                    "None" -> NullLit(tok.line)
                    "input" -> {
                        expectSymbol("(", "Expected '(' after input")
                        val prompt = if (!checkSymbol(")")) parseExpr() else null
                        expectSymbol(")", "Expected ')' after input")
                        InputExpr(prompt, InputParseMode.STRING, tok.line)
                    }
                    else -> {
                        if (matchSymbol("(")) {
                            val args = mutableListOf<Expr>()
                            if (!checkSymbol(")")) {
                                do {
                                    if (checkSymbol(")")) break
                                    args.add(parseExpr())
                                } while (matchSymbol(","))
                            }
                            expectSymbol(")", "Expected ')' after call arguments")
                            CallExpr(tok.lexeme, args, tok.line)
                        } else {
                            VarExpr(tok.lexeme, tok.line)
                        }
                    }
                }
            }
            TokenType.SYMBOL -> when (tok.lexeme) {
                "(" -> {
                    advance()
                    if (matchSymbol(")")) {
                        TupleLit(emptyList(), tok.line)
                    } else {
                        val first = parseExpr()
                        if (matchSymbol(",")) {
                            val elems = mutableListOf(first)
                            if (!checkSymbol(")")) {
                                do {
                                    if (checkSymbol(")")) break
                                    elems.add(parseExpr())
                                } while (matchSymbol(","))
                            }
                            expectSymbol(")", "Expected ')' to close tuple")
                            TupleLit(elems, tok.line)
                        } else {
                            expectSymbol(")", "Expected ')'")
                            first
                        }
                    }
                }
                "[" -> {
                    advance()
                    if (matchSymbol("]")) {
                        ListLit(emptyList(), tok.line)
                    } else {
                        val first = parseExpr()
                        // List comprehension: [expr for x in iterable (if cond)]
                        if (matchIdent("for")) {
                            val loopVar = expectIdent("Expected variable in list comprehension").lexeme
                            if (!matchIdent("in")) {
                                throw ParseException(peek().line, peek().column, "Expected 'in' in list comprehension")
                            }
                            val iter = parseExpr()
                            val filter = if (matchIdent("if")) parseExpr() else null
                            expectSymbol("]", "Expected ']' after list comprehension")
                            ListCompExpr(first, loopVar, iter, filter, tok.line)
                        } else {
                            val elems = mutableListOf(first)
                            while (matchSymbol(",")) {
                                if (checkSymbol("]")) break
                                elems.add(parseExpr())
                            }
                            expectSymbol("]", "Expected ']' to close list literal")
                            ListLit(elems, tok.line)
                        }
                    }
                }
                "{" -> {
                    advance()
                    if (matchSymbol("}")) {
                        DictLit(emptyList(), tok.line)
                    } else {
                        val first = parseExpr()
                        if (matchSymbol(":")) {
                            val firstVal = parseExpr()
                            val entries = mutableListOf(first to firstVal)
                            while (matchSymbol(",")) {
                                if (checkSymbol("}")) break
                                val k = parseExpr()
                                expectSymbol(":", "Expected ':' in dict literal")
                                val v = parseExpr()
                                entries.add(k to v)
                            }
                            expectSymbol("}", "Expected '}' to close dict literal")
                            DictLit(entries, tok.line)
                        } else {
                            val elems = mutableListOf(first)
                            while (matchSymbol(",")) {
                                if (checkSymbol("}")) break
                                elems.add(parseExpr())
                            }
                            expectSymbol("}", "Expected '}' to close set literal")
                            SetLit(elems, tok.line)
                        }
                    }
                }
                else -> throw ParseException(tok.line, tok.column, "Unexpected symbol '${tok.lexeme}'")
            }
            else -> throw ParseException(tok.line, tok.column, "Unexpected token '${tok.lexeme}'")
        }
    }

    private fun consumeLineEnd() {
        if (check(TokenType.NEWLINE)) {
            advance()
        } else if (!check(TokenType.EOF) && !check(TokenType.DEDENT)) {
            throw ParseException(
                peek().line,
                peek().column,
                "Unexpected token '${peek().lexeme}' at end of statement"
            )
        }
    }

    private fun skipNewlines() {
        while (check(TokenType.NEWLINE)) advance()
    }

    private fun expectNewline() {
        if (!match(TokenType.NEWLINE)) {
            throw ParseException(peek().line, peek().column, "Expected newline before indented block")
        }
    }

    private fun isAtEnd(): Boolean = peek().type == TokenType.EOF
    private fun peek(): Token = tokens[idx.coerceAtMost(tokens.lastIndex)]
    private fun peekNext(): Token = tokens[(idx + 1).coerceAtMost(tokens.lastIndex)]
    private fun advance(): Token {
        val t = peek()
        if (idx < tokens.lastIndex) idx++
        return t
    }

    private fun check(type: TokenType): Boolean = peek().type == type
    private fun checkIdent(name: String): Boolean = peek().type == TokenType.IDENT && peek().lexeme == name
    private fun checkSymbol(sym: String): Boolean = peek().type == TokenType.SYMBOL && peek().lexeme == sym

    private fun match(type: TokenType): Boolean {
        if (check(type)) {
            advance()
            return true
        }
        return false
    }

    private fun matchIdent(name: String): Boolean {
        if (checkIdent(name)) {
            advance()
            return true
        }
        return false
    }

    private fun matchSymbol(sym: String): Boolean {
        if (checkSymbol(sym)) {
            advance()
            return true
        }
        return false
    }

    private fun expect(type: TokenType, msg: String): Token {
        if (check(type)) return advance()
        throw ParseException(peek().line, peek().column, msg)
    }

    private fun expectIdent(msg: String): Token {
        if (check(TokenType.IDENT)) return advance()
        throw ParseException(peek().line, peek().column, msg)
    }

    private fun expectSymbol(sym: String, msg: String): Token {
        if (checkSymbol(sym)) return advance()
        throw ParseException(peek().line, peek().column, msg, "Missing '$sym'")
    }
}
