package com.example.engine

class CLikeParser(
    private val tokens: List<Token>,
    private val language: CodeLanguage
) {
    private var idx = 0

    private val modifiers = setOf(
        "public", "private", "protected", "static", "final", "const", "virtual", "inline", "override", "explicit"
    )
    private val numericQualifiers = setOf("unsigned", "signed", "short", "long")
    private val primitiveTypes = setOf(
        "int", "long", "short", "byte", "float", "double", "boolean", "bool", "char", "void",
        "String", "string", "auto", "var", "Scanner", "vector", "ArrayList", "List", "size_t"
    )
    private val controlKeywords = setOf(
        "return", "if", "else", "while", "do", "for", "switch", "case", "default",
        "break", "continue", "try", "catch", "finally", "throw", "delete", "new",
        "true", "false", "null", "nullptr", "this", "super", "cout", "cin"
    )

    fun parseProgram(): Program {
        val classes = mutableListOf<ClassDecl>()
        val functions = mutableListOf<FuncDecl>()
        val topLevel = mutableListOf<Stmt>()

        while (!isAtEnd()) {
            // Skip Java annotations like @Override
            if (checkSymbol("@")) {
                advance()
                if (peek().type == TokenType.IDENT) advance()
                if (matchSymbol("(")) {
                    while (!isAtEnd() && !checkSymbol(")")) advance()
                    matchSymbol(")")
                }
                continue
            }

            // Skip Java package/import and C++ using namespace
            if (checkIdent("import") || checkIdent("package") || checkIdent("using")) {
                skipUntilSemicolon()
                continue
            }

            val saved = idx
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) {
                advance()
            }

            if (checkIdent("class") || checkIdent("struct")) {
                classes.add(parseClassOrStruct())
            } else {
                idx = saved
                if (looksLikeFunctionDecl()) {
                    functions.add(parseFuncDecl())
                } else {
                    val s = parseStmt()
                    // Mark top-level variables as global
                    topLevel.add(markGlobal(s))
                }
            }
        }

        val hoistedFunctions = functions.toMutableList()
        if (language == CodeLanguage.JAVA) {
            classes.forEach { cls ->
                cls.methods.filter { it.isStatic }.forEach { hoistedFunctions.add(it) }
            }
        }

        return Program(
            language = language,
            classes = classes,
            functions = hoistedFunctions,
            topLevelStmts = topLevel
        )
    }

    private fun markGlobal(stmt: Stmt): Stmt = when (stmt) {
        is VarDeclStmt -> stmt.copy(isGlobal = true)
        is MultiStmt -> stmt.copy(stmts = stmt.stmts.map { markGlobal(it) })
        else -> stmt
    }

    private fun parseClassOrStruct(): ClassDecl {
        val start = advance() // class or struct
        val name = expectIdent("Expected class or struct name").lexeme
        var superClass: String? = null

        // Java: extends Base / implements I
        // C++: : public Base
        if (matchIdent("extends")) {
            superClass = expectIdent("Expected superclass name").lexeme
        } else if (matchSymbol(":")) {
            if (peek().lexeme in setOf("public", "private", "protected")) advance()
            if (peek().type == TokenType.IDENT) superClass = advance().lexeme
        }
        while (!isAtEnd() && !checkSymbol("{")) advance()
        expectSymbol("{", "Expected '{' to start class body")

        val fields = mutableListOf<FieldDecl>()
        val constructors = mutableListOf<FuncDecl>()
        val methods = mutableListOf<FuncDecl>()
        var destructor: FuncDecl? = null

        while (!isAtEnd() && !checkSymbol("}")) {
            if (checkSymbol("@")) {
                advance()
                if (peek().type == TokenType.IDENT) advance()
                continue
            }

            // C++ visibility labels: public: private: protected:
            if (peek().type == TokenType.IDENT &&
                peek().lexeme in setOf("public", "private", "protected") &&
                peekNext().lexeme == ":"
            ) {
                advance()
                advance()
                continue
            }

            // C++ destructor: ~ClassName() { ... }
            if (checkSymbol("~") && peekNext().lexeme == name) {
                val dLine = advance().line
                advance() // name
                parseParamList()
                val body = parseBraceBlock()
                destructor = FuncDecl(
                    name = "~$name",
                    params = emptyList(),
                    body = body,
                    returnType = "void",
                    isDestructor = true,
                    line = dLine
                )
                continue
            }

            val saved = idx
            var isStatic = false
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) {
                if (peek().lexeme == "static") isStatic = true
                advance()
            }

            // Constructor: ClassName(...)
            if (checkIdent(name) && peekNext().lexeme == "(") {
                constructors.add(parseConstructor(name))
                continue
            }

            idx = saved
            if (looksLikeFunctionDecl()) {
                methods.add(parseFuncDecl())
            } else {
                var fieldStatic = false
                while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) {
                    if (peek().lexeme == "static") fieldStatic = true
                    advance()
                }
                val (fieldType, _, _) = parseTypeSpec()
                do {
                    while (matchSymbol("*") || matchSymbol("&")) { /* pointer/ref on declarator */ }
                    val fieldName = expectIdent("Expected field name")
                    if (matchSymbol("[")) {
                        if (!checkSymbol("]")) parseExpr()
                        expectSymbol("]", "Expected ']'")
                    }
                    val init = if (matchSymbol("=")) parseInitializerExpr() else null
                    fields.add(FieldDecl(fieldName.lexeme, fieldType, init, isStatic = fieldStatic, line = fieldName.line))
                } while (matchSymbol(","))
                expectSymbol(";", "Expected ';' after field declaration")
            }
        }

        expectSymbol("}", "Expected '}' to close class '$name'")
        matchSymbol(";")
        return ClassDecl(
            name = name,
            superClass = superClass,
            fields = fields,
            constructors = constructors,
            methods = methods,
            destructor = destructor,
            line = start.line
        )
    }

    private fun parseConstructor(className: String): FuncDecl {
        val start = advance()
        val params = parseParamList()
        // Optional C++ member initializer list: : x(a), y(b)
        val extraInits = mutableListOf<Stmt>()
        if (matchSymbol(":")) {
            do {
                val fieldName = expectIdent("Expected member name in initializer list")
                val initExpr = if (matchSymbol("(")) {
                    val e = parseExpr()
                    expectSymbol(")", "Expected ')'")
                    e
                } else if (matchSymbol("{")) {
                    val e = parseExpr()
                    expectSymbol("}", "Expected '}'")
                    e
                } else {
                    NullLit(fieldName.line)
                }
                extraInits.add(
                    FieldAssignStmt(VarExpr("this", fieldName.line), fieldName.lexeme, "=", initExpr, fieldName.line)
                )
            } while (matchSymbol(","))
        }
        val body = extraInits + parseBraceBlock()
        return FuncDecl(
            name = className,
            params = params,
            body = body,
            returnType = className,
            isStatic = false,
            isConstructor = true,
            line = start.line
        )
    }

    private fun looksLikeFunctionDecl(): Boolean {
        val saved = idx
        try {
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
            if (!canStartType()) return false
            parseTypeSpec()
            if (peek().type != TokenType.IDENT) return false
            advance() // function name
            if (!checkSymbol("(")) return false
            // Distinguish `Hero h("Nova", 100);` (C++ direct-init var decl) from `int foo(int x) {`
            // Scan matching ')' and check whether '{' (or const/override before '{') follows!
            var depth = 0
            while (!isAtEnd()) {
                val t = advance()
                if (t.lexeme == "(") depth++
                else if (t.lexeme == ")") {
                    depth--
                    if (depth == 0) break
                }
            }
            while (peek().type == TokenType.IDENT && peek().lexeme in setOf("const", "override", "noexcept", "throws")) {
                advance()
                if (tokens[idx - 1].lexeme == "throws" && peek().type == TokenType.IDENT) advance()
            }
            return checkSymbol("{") || checkSymbol(";")
        } catch (_: Exception) {
            return false
        } finally {
            idx = saved
        }
    }

    private fun parseFuncDecl(): FuncDecl {
        val startLine = peek().line
        var isStatic = false
        while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) {
            if (peek().lexeme == "static") isStatic = true
            advance()
        }
        val (retType, _, _) = parseTypeSpec()
        val nameTok = expectIdent("Expected function name")
        val params = parseParamList()
        while (peek().type == TokenType.IDENT && peek().lexeme in setOf("const", "override", "noexcept", "throws")) {
            val kw = advance().lexeme
            if (kw == "throws" && peek().type == TokenType.IDENT) advance()
        }
        if (matchSymbol(";")) {
            return FuncDecl(
                name = nameTok.lexeme,
                params = params,
                body = emptyList(),
                returnType = retType,
                isStatic = isStatic,
                line = startLine
            )
        }
        val body = parseBraceBlock()
        return FuncDecl(
            name = nameTok.lexeme,
            params = params,
            body = body,
            returnType = retType,
            isStatic = isStatic,
            line = startLine
        )
    }

    private fun parseParamList(): List<Param> {
        expectSymbol("(", "Expected '(' before parameter list")
        val params = mutableListOf<Param>()
        if (!checkSymbol(")")) {
            do {
                if (checkSymbol(")")) break
                while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
                val (pType, typePtr, typeRef) = parseTypeSpec()
                var isPtr = typePtr
                var isRef = typeRef
                while (checkSymbol("*") || checkSymbol("&")) {
                    if (advance().lexeme == "*") isPtr = true else isRef = true
                }
                val pName = expectIdent("Expected parameter name")
                while (matchSymbol("[")) {
                    if (!checkSymbol("]")) parseExpr()
                    expectSymbol("]", "Expected ']'")
                }
                params.add(Param(pName.lexeme, pType, isReference = isRef, isPointer = isPtr))
            } while (matchSymbol(","))
        }
        expectSymbol(")", "Expected ')' after parameter list")
        return params
    }

    private fun parseBraceBlock(): List<Stmt> {
        expectSymbol("{", "Expected '{' to open block")
        val stmts = mutableListOf<Stmt>()
        while (!isAtEnd() && !checkSymbol("}")) {
            stmts.add(parseStmt())
        }
        expectSymbol("}", "Expected '}' to close block")
        return stmts
    }

    private fun parseSingleOrBlock(): List<Stmt> =
        if (checkSymbol("{")) parseBraceBlock() else listOf(parseStmt())

    private fun parseStmt(): Stmt {
        val tok = peek()
        return when {
            checkSymbol(";") -> {
                advance()
                ExprStmt(NullLit(tok.line), tok.line)
            }
            checkSymbol("{") -> MultiStmt(parseBraceBlock(), tok.line)
            checkIdent("if") -> parseIfStmt()
            checkIdent("switch") -> parseSwitchStmt()
            checkIdent("while") -> parseWhileStmt()
            checkIdent("do") -> parseDoWhileStmt()
            checkIdent("for") -> parseForStmt()
            checkIdent("try") -> parseTryCatchStmt()
            checkIdent("throw") -> {
                advance()
                val ex = if (!checkSymbol(";")) parseExpr() else null
                expectSymbol(";", "Expected ';' after throw")
                ThrowStmt(ex, tok.line)
            }
            checkIdent("delete") -> {
                advance()
                var isArr = false
                if (matchSymbol("[")) {
                    expectSymbol("]", "Expected ']' in delete[]")
                    isArr = true
                }
                val target = parseExpr()
                expectSymbol(";", "Expected ';' after delete")
                DeleteStmt(target, isArr, tok.line)
            }
            checkIdent("return") -> {
                advance()
                val value = if (!checkSymbol(";")) parseExpr() else null
                expectSymbol(";", "Expected ';' after return statement")
                ReturnStmt(value, tok.line)
            }
            checkIdent("break") -> {
                advance()
                expectSymbol(";", "Expected ';' after break")
                BreakStmt(tok.line)
            }
            checkIdent("continue") -> {
                advance()
                expectSymbol(";", "Expected ';' after continue")
                ContinueStmt(tok.line)
            }
            isCoutStmt() -> parseCoutStmt()
            isCinStmt() -> parseCinStmt()
            isGetlineStmt() -> parseGetlineStmt()
            isSystemOutStmt() -> parseSystemOutStmt()
            looksLikeVarDecl() -> parseVarDecl(requireSemi = true)
            else -> parseAssignOrExprStmt(requireSemi = true)
        }
    }

    private fun parseIfStmt(): IfStmt {
        val start = advance()
        expectSymbol("(", "Expected '(' after 'if'")
        val cond = parseExpr()
        expectSymbol(")", "Expected ')' after if condition")
        val thenBranch = parseSingleOrBlock()
        val elseBranch = if (matchIdent("else")) {
            if (checkIdent("if")) listOf(parseIfStmt()) else parseSingleOrBlock()
        } else {
            emptyList()
        }
        return IfStmt(cond, thenBranch, elseBranch, start.line)
    }

    private fun parseSwitchStmt(): SwitchStmt {
        val start = advance() // switch
        expectSymbol("(", "Expected '(' after 'switch'")
        val subject = parseExpr()
        expectSymbol(")", "Expected ')' after switch expression")
        expectSymbol("{", "Expected '{' to open switch body")

        val cases = mutableListOf<SwitchCase>()
        while (!isAtEnd() && !checkSymbol("}")) {
            val caseLine = peek().line
            val matchExpr: Expr? = when {
                matchIdent("case") -> {
                    val e = parseExpr()
                    expectSymbol(":", "Expected ':' after case value")
                    e
                }
                matchIdent("default") -> {
                    expectSymbol(":", "Expected ':' after default")
                    null
                }
                else -> throw ParseException(peek().line, peek().column, "Expected 'case' or 'default' inside switch")
            }
            val body = mutableListOf<Stmt>()
            while (!isAtEnd() && !checkSymbol("}") && !checkIdent("case") && !checkIdent("default")) {
                body.add(parseStmt())
            }
            cases.add(SwitchCase(matchExpr, body, caseLine))
        }
        expectSymbol("}", "Expected '}' to close switch")
        return SwitchStmt(subject, cases, start.line)
    }

    private fun parseWhileStmt(): WhileStmt {
        val start = advance()
        expectSymbol("(", "Expected '(' after 'while'")
        val cond = parseExpr()
        expectSymbol(")", "Expected ')' after while condition")
        val body = parseSingleOrBlock()
        return WhileStmt(cond, body, start.line)
    }

    private fun parseDoWhileStmt(): DoWhileStmt {
        val start = advance() // do
        val body = parseSingleOrBlock()
        if (!matchIdent("while")) {
            throw ParseException(peek().line, peek().column, "Expected 'while' after do block")
        }
        expectSymbol("(", "Expected '(' after 'while'")
        val cond = parseExpr()
        expectSymbol(")", "Expected ')' after do-while condition")
        expectSymbol(";", "Expected ';' after do-while statement")
        return DoWhileStmt(body, cond, start.line)
    }

    private fun parseTryCatchStmt(): TryCatchStmt {
        val start = advance() // try
        val tryBody = parseBraceBlock()
        var catchVar: String? = null
        var catchType: String? = null
        var catchBody: List<Stmt> = emptyList()
        var finallyBody: List<Stmt> = emptyList()

        if (matchIdent("catch")) {
            expectSymbol("(", "Expected '(' after catch")
            if (checkSymbol(".") && peekAt(1).lexeme == "." && peekAt(2).lexeme == ".") {
                advance(); advance(); advance()
                catchType = "..."
            } else {
                while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
                val (cType, _, _) = parseTypeSpec()
                catchType = cType
                while (matchSymbol("&") || matchSymbol("*")) { /* ignore */ }
                if (peek().type == TokenType.IDENT) {
                    catchVar = advance().lexeme
                }
            }
            expectSymbol(")", "Expected ')' after catch parameter")
            catchBody = parseBraceBlock()
        }
        if (matchIdent("finally")) {
            finallyBody = parseBraceBlock()
        }
        return TryCatchStmt(tryBody, catchVar, catchType, catchBody, finallyBody, start.line)
    }

    private fun parseForStmt(): Stmt {
        val start = advance()
        expectSymbol("(", "Expected '(' after 'for'")

        val saved = idx
        if (looksLikeForEachHeader()) {
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
            parseTypeSpec()
            while (matchSymbol("&") || matchSymbol("*")) { /* ignore */ }
            val varName = expectIdent("Expected loop variable").lexeme
            expectSymbol(":", "Expected ':' in for-each loop")
            val iterable = parseExpr()
            expectSymbol(")", "Expected ')' after for-each header")
            val body = parseSingleOrBlock()
            return ForRangeStmt(varName, iterable, body, start.line)
        }
        idx = saved

        val init: Stmt? = when {
            checkSymbol(";") -> {
                advance()
                null
            }
            looksLikeVarDecl() -> parseVarDecl(requireSemi = true)
            else -> parseAssignOrExprStmt(requireSemi = true)
        }

        val cond: Expr? = if (!checkSymbol(";")) parseExpr() else null
        expectSymbol(";", "Expected ';' after for condition")

        val update: Stmt? = if (!checkSymbol(")")) {
            parseAssignOrExprStmt(requireSemi = false)
        } else null
        expectSymbol(")", "Expected ')' after for header")

        val body = parseSingleOrBlock()
        return ForClassicStmt(init, cond, update, body, start.line)
    }

    private fun looksLikeForEachHeader(): Boolean {
        val saved = idx
        try {
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
            if (!canStartType()) return false
            parseTypeSpec()
            while (matchSymbol("&") || matchSymbol("*")) { /* ignore */ }
            if (peek().type != TokenType.IDENT) return false
            advance()
            return checkSymbol(":")
        } catch (_: Exception) {
            return false
        } finally {
            idx = saved
        }
    }

    private fun isCoutStmt(): Boolean {
        if (checkIdent("cout")) return true
        if (checkIdent("std") && peekAt(1).lexeme == "::" && peekAt(2).lexeme == "cout") return true
        return false
    }

    private fun parseCoutStmt(): Stmt {
        val startLine = peek().line
        if (matchIdent("std")) expectSymbol("::", "Expected '::'")
        expectIdent("Expected cout")

        // Support stream methods like cout.precision(2); or cout.flush();
        if (matchSymbol(".")) {
            expectIdent("Expected cout method name")
            if (matchSymbol("(")) {
                if (!checkSymbol(")")) {
                    do {
                        if (checkSymbol(")")) break
                        parseExpr()
                    } while (matchSymbol(","))
                }
                expectSymbol(")", "Expected ')' after cout method arguments")
            }
            expectSymbol(";", "Expected ';' after cout method call")
            return ExprStmt(NullLit(startLine), startLine)
        }

        if (checkSymbol(">>")) {
            throw ParseException(
                peek().line,
                peek().column,
                "Use '<<' with cout instead of '>>'",
                "Write cout << value;"
            )
        }

        val args = mutableListOf<Expr>()
        var appendNewline = false
        while (matchSymbol("<<")) {
            if (checkIdent("endl") || (checkIdent("std") && peekAt(1).lexeme == "::" && peekAt(2).lexeme == "endl")) {
                if (matchIdent("std")) expectSymbol("::", "Expected '::'")
                advance()
                appendNewline = true
            } else {
                args.add(parseExpr())
            }
        }
        expectSymbol(";", "Expected ';' after cout statement")
        return PrintStmt(args = args, appendNewline = appendNewline, separator = "", line = startLine)
    }

    private fun isCinStmt(): Boolean {
        if (checkIdent("cin")) return true
        if (checkIdent("std") && peekAt(1).lexeme == "::" && peekAt(2).lexeme == "cin") return true
        return false
    }

    private fun parseCinStmt(): Stmt {
        val startLine = peek().line
        if (matchIdent("std")) expectSymbol("::", "Expected '::'")
        expectIdent("Expected cin")

        // Support stream methods: cin.ignore(), cin.clear(), cin.get(ch), cin.getline(buf, size)
        if (matchSymbol(".")) {
            val methodName = expectIdent("Expected cin method name").lexeme
            val args = mutableListOf<Expr>()
            if (matchSymbol("(")) {
                if (!checkSymbol(")")) {
                    do {
                        if (checkSymbol(")")) break
                        args.add(parseExpr())
                    } while (matchSymbol(","))
                }
                expectSymbol(")", "Expected ')' after cin.$methodName arguments")
            }
            expectSymbol(";", "Expected ';' after cin.$methodName")
            return if ((methodName == "get" || methodName == "getline") && args.isNotEmpty()) {
                CinStmt(targets = listOf(args.first()), isLineRead = methodName == "getline", line = startLine)
            } else {
                ExprStmt(NullLit(startLine), startLine)
            }
        }

        if (checkSymbol("<<")) {
            throw ParseException(
                peek().line,
                peek().column,
                "Use '>>' with cin instead of '<<'",
                "Write cin >> variable;"
            )
        }

        val inputManipulators = setOf("ws", "skipws", "noskipws", "dec", "hex", "oct", "boolalpha", "noboolalpha")
        val targets = mutableListOf<Expr>()
        while (matchSymbol(">>")) {
            // Skip optional stream manipulators like ws, std::ws, std::hex, etc.
            if (peek().type == TokenType.IDENT && peek().lexeme in inputManipulators) {
                advance()
                continue
            }
            if (checkIdent("std") && peekAt(1).lexeme == "::" &&
                peekAt(2).type == TokenType.IDENT && peekAt(2).lexeme in inputManipulators
            ) {
                advance(); advance(); advance()
                continue
            }
            targets.add(parseUnary())
        }

        if (targets.isEmpty() && !checkSymbol(";")) {
            throw ParseException(
                peek().line,
                peek().column,
                "Expected '>>' after cin",
                "Write cin >> variable;"
            )
        }
        expectSymbol(";", "Expected ';' after cin statement")
        return CinStmt(targets = targets, isLineRead = false, line = startLine)
    }

    private fun isGetlineStmt(): Boolean {
        if (checkIdent("getline") && peekAt(1).lexeme == "(") return true
        if (checkIdent("std") && peekAt(1).lexeme == "::" && peekAt(2).lexeme == "getline" && peekAt(3).lexeme == "(") return true
        return false
    }

    private fun parseGetlineStmt(): Stmt {
        val startLine = peek().line
        if (matchIdent("std")) expectSymbol("::", "Expected '::'")
        expectIdent("Expected getline")
        expectSymbol("(", "Expected '(' after getline")
        // First argument is stream (e.g. cin or std::cin)
        if (matchIdent("std")) expectSymbol("::", "Expected '::'")
        if (matchIdent("cin")) {
            // consumed stream
        } else {
            parseExpr()
        }
        expectSymbol(",", "Expected ',' in getline(cin, target)")
        val target = parseUnary()
        if (matchSymbol(",")) {
            // Optional delimiter argument
            parseExpr()
        }
        expectSymbol(")", "Expected ')' after getline")
        expectSymbol(";", "Expected ';' after getline statement")
        return CinStmt(targets = listOf(target), isLineRead = true, line = startLine)
    }

    private fun isSystemOutStmt(): Boolean {
        return checkIdent("System") &&
            peekAt(1).lexeme == "." &&
            peekAt(2).lexeme == "out" &&
            peekAt(3).lexeme == "." &&
            (peekAt(4).lexeme == "println" || peekAt(4).lexeme == "print")
    }

    private fun parseSystemOutStmt(): PrintStmt {
        val startLine = peek().line
        advance(); expectSymbol(".", "Expected '.'")
        advance(); expectSymbol(".", "Expected '.'")
        val fnName = advance().lexeme
        expectSymbol("(", "Expected '('")
        val args = mutableListOf<Expr>()
        if (!checkSymbol(")")) {
            do {
                if (checkSymbol(")")) break
                args.add(parseExpr())
            } while (matchSymbol(","))
        }
        expectSymbol(")", "Expected ')'")
        expectSymbol(";", "Expected ';' after System.out.$fnName")
        return PrintStmt(args = args, appendNewline = fnName == "println", separator = "", line = startLine)
    }

    private fun looksLikeVarDecl(): Boolean {
        val saved = idx
        try {
            while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) advance()
            if (!canStartType()) return false
            parseTypeSpec()
            while (matchSymbol("*") || matchSymbol("&")) { /* declarator ptr/ref */ }
            if (peek().type != TokenType.IDENT) return false
            advance() // variable name
            // Optional array brackets: int arr[] or int grid[2][3]
            while (matchSymbol("[")) {
                if (!checkSymbol("]")) parseExpr()
                expectSymbol("]", "Expected ']'")
            }
            val nextLex = peek().lexeme
            return nextLex in setOf("=", ";", ",", "(", "{")
        } catch (_: Exception) {
            return false
        } finally {
            idx = saved
        }
    }

    private fun parseVarDecl(requireSemi: Boolean): Stmt {
        val startLine = peek().line
        var isStatic = false
        while (peek().type == TokenType.IDENT && peek().lexeme in modifiers) {
            if (peek().lexeme == "static") isStatic = true
            advance()
        }
        val (baseType, basePtr, baseRef) = parseTypeSpec()
        val decls = mutableListOf<VarDeclStmt>()

        do {
            var isPtr = basePtr
            var isRef = baseRef
            while (checkSymbol("*") || checkSymbol("&")) {
                if (advance().lexeme == "*") isPtr = true else isRef = true
            }
            val nameTok = expectIdent("Expected variable name")
            val dimSizes = mutableListOf<Expr?>()
            while (matchSymbol("[")) {
                val sz = if (!checkSymbol("]")) parseExpr() else null
                expectSymbol("]", "Expected ']'")
                dimSizes.add(sz)
            }

            val fullType = buildString {
                append(baseType)
                if (isPtr) append("*")
                if (isRef) append("&")
                repeat(dimSizes.size) { append("[]") }
            }

            val init: Expr? = when {
                matchSymbol("=") -> parseInitializerExpr()
                // C++ direct constructor / value initialization: Hero p1("Nova", 100); or int x(5);
                checkSymbol("(") -> {
                    advance()
                    val args = mutableListOf<Expr>()
                    if (!checkSymbol(")")) {
                        do {
                            if (checkSymbol(")")) break
                            args.add(parseExpr())
                        } while (matchSymbol(","))
                    }
                    expectSymbol(")", "Expected ')' in initializer")
                    if (baseType in primitiveTypes && args.size == 1) {
                        args.first()
                    } else {
                        NewObjectExpr(baseType, args, isHeapAllocated = false, line = nameTok.line)
                    }
                }
                // C++ uniform brace init: Hero p1{"Nova", 100}; or int x{5};
                checkSymbol("{") -> {
                    val braceLine = advance().line
                    val args = mutableListOf<Expr>()
                    if (!checkSymbol("}")) {
                        do {
                            if (checkSymbol("}")) break
                            args.add(parseInitializerExpr())
                        } while (matchSymbol(","))
                    }
                    expectSymbol("}", "Expected '}' in brace initializer")
                    when {
                        dimSizes.isNotEmpty() || baseType.startsWith("vector") -> ListLit(args, braceLine)
                        baseType in primitiveTypes && args.size == 1 -> args.first()
                        else -> NewObjectExpr(baseType, args, isHeapAllocated = false, line = braceLine)
                    }
                }
                dimSizes.size == 2 && dimSizes[0] != null && dimSizes[1] != null -> {
                    NewArrayExpr(baseType, dimSizes[0]!!, dimSizes[1], nameTok.line)
                }
                dimSizes.size == 1 && dimSizes[0] != null -> {
                    NewArrayExpr(baseType, dimSizes[0]!!, null, nameTok.line)
                }
                else -> null
            }

            decls.add(
                VarDeclStmt(
                    name = nameTok.lexeme,
                    typeName = fullType,
                    initializer = init,
                    isPointer = isPtr,
                    isReference = isRef,
                    isStatic = isStatic,
                    line = nameTok.line
                )
            )
        } while (matchSymbol(","))

        if (requireSemi) {
            expectSymbol(";", "Expected ';' after variable declaration")
        }
        return if (decls.size == 1) decls.first() else MultiStmt(decls, startLine)
    }

    private fun parseInitializerExpr(): Expr {
        if (checkSymbol("{")) {
            val start = advance()
            val elems = mutableListOf<Expr>()
            if (!checkSymbol("}")) {
                do {
                    if (checkSymbol("}")) break
                    elems.add(parseInitializerExpr())
                } while (matchSymbol(","))
            }
            expectSymbol("}", "Expected '}' to close initializer list")
            return ListLit(elems, start.line)
        }
        return parseExpr()
    }

    private fun parseAssignOrExprStmt(requireSemi: Boolean): Stmt {
        val startLine = peek().line
        val expr = parseExpr()
        val assignOps = setOf("=", "+=", "-=", "*=", "/=", "%=")
        val stmt: Stmt = if (peek().type == TokenType.SYMBOL && peek().lexeme in assignOps) {
            val op = advance().lexeme
            val rhs = parseInitializerExpr()
            when (expr) {
                is VarExpr -> AssignStmt(expr.name, op, rhs, startLine)
                is DerefExpr -> DerefAssignStmt(expr.pointerExpr, op, rhs, startLine)
                is IndexExpr -> IndexAssignStmt(expr.target, expr.index, op, rhs, startLine)
                is FieldAccessExpr -> FieldAssignStmt(expr.target, expr.field, op, rhs, startLine)
                else -> throw ParseException(startLine, 1, "Invalid assignment target")
            }
        } else {
            ExprStmt(expr, startLine)
        }
        if (requireSemi) {
            expectSymbol(";", "Expected ';' at end of statement")
        }
        return stmt
    }

    private fun canStartType(): Boolean {
        val tok = peek()
        if (tok.type != TokenType.IDENT) return false
        if (tok.lexeme in controlKeywords) return false
        if (tok.lexeme in primitiveTypes || tok.lexeme in numericQualifiers || tok.lexeme == "std") return true
        // Custom class/struct type: `Hero h`, `Hero* p`, `Hero& r`, `Hero[] arr`, `Box<int> b`
        val next = peekNext()
        return next.type == TokenType.IDENT ||
            next.lexeme == "<" ||
            next.lexeme == "*" ||
            next.lexeme == "&" ||
            (next.lexeme == "[" && peekAt(2).lexeme == "]")
    }

    // Returns (typeName, isPointer, isReference)
    private fun parseTypeSpec(): Triple<String, Boolean, Boolean> {
        val sb = StringBuilder()
        if (checkIdent("std") && peekNext().lexeme == "::") {
            advance()
            advance()
        }
        // Support multi-word numeric types: unsigned long long, long long int, short int, etc.
        if (peek().type == TokenType.IDENT && peek().lexeme in numericQualifiers) {
            sb.append(advance().lexeme)
            while (peek().type == TokenType.IDENT && (peek().lexeme in numericQualifiers || peek().lexeme in setOf("int", "double", "char"))) {
                sb.append(" ").append(advance().lexeme)
            }
        } else {
            sb.append(expectIdent("Expected type name").lexeme)
        }

        if (matchSymbol("<")) {
            sb.append("<")
            var depth = 1
            while (!isAtEnd() && depth > 0) {
                val t = advance()
                if (t.lexeme == "<") depth++
                if (t.lexeme == ">") depth--
                sb.append(t.lexeme)
            }
        }
        // Optional Java array brackets: int[] or int[][]
        while (checkSymbol("[") && peekNext().lexeme == "]") {
            advance()
            advance()
            sb.append("[]")
        }
        var isPtr = false
        var isRef = false
        while (checkSymbol("*") || checkSymbol("&")) {
            if (advance().lexeme == "*") isPtr = true else isRef = true
        }
        return Triple(sb.toString(), isPtr, isRef)
    }

    // Expressions
    private fun parseExpr(): Expr = parseTernary()

    private fun parseTernary(): Expr {
        val cond = parseOr()
        if (matchSymbol("?")) {
            val thenExpr = parseExpr()
            expectSymbol(":", "Expected ':' in ternary expression")
            val elseExpr = parseTernary()
            return TernaryExpr(cond, thenExpr, elseExpr, cond.line)
        }
        return cond
    }

    private fun parseOr(): Expr {
        var left = parseAnd()
        while (matchSymbol("||")) {
            left = BinaryExpr(left, "||", parseAnd(), left.line)
        }
        return left
    }

    private fun parseAnd(): Expr {
        var left = parseEquality()
        while (matchSymbol("&&")) {
            left = BinaryExpr(left, "&&", parseEquality(), left.line)
        }
        return left
    }

    private fun parseEquality(): Expr {
        var left = parseRelational()
        while (peek().type == TokenType.SYMBOL && (peek().lexeme == "==" || peek().lexeme == "!=")) {
            val op = advance().lexeme
            left = BinaryExpr(left, op, parseRelational(), left.line)
        }
        return left
    }

    private fun parseRelational(): Expr {
        var left = parseAdditive()
        while (peek().type == TokenType.SYMBOL && peek().lexeme in setOf("<", "<=", ">", ">=")) {
            val op = advance().lexeme
            left = BinaryExpr(left, op, parseAdditive(), left.line)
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
        var left = parseUnary()
        while (peek().type == TokenType.SYMBOL && peek().lexeme in setOf("*", "/", "%")) {
            val op = advance().lexeme
            left = BinaryExpr(left, op, parseUnary(), left.line)
        }
        return left
    }

    private fun parseUnary(): Expr {
        val tok = peek()
        // C-style cast: (int)x, (double)a
        if (checkSymbol("(") && peekAt(1).type == TokenType.IDENT &&
            peekAt(1).lexeme in primitiveTypes && peekAt(2).lexeme == ")"
        ) {
            advance()
            val targetType = advance().lexeme
            advance()
            return CastExpr(targetType, parseUnary(), tok.line)
        }
        // C++ address-of (&var)
        if (checkSymbol("&")) {
            advance()
            val target = expectIdent("Expected variable name after '&'")
            return AddressOfExpr(target.lexeme, tok.line)
        }
        // C++ pointer dereference (*ptr)
        if (checkSymbol("*")) {
            advance()
            return DerefExpr(parseUnary(), tok.line)
        }
        if (tok.type == TokenType.SYMBOL && tok.lexeme in setOf("-", "+", "!", "++", "--")) {
            advance()
            return UnaryExpr(tok.lexeme, parseUnary(), tok.line)
        }
        return parsePostfix()
    }

    private fun parsePostfix(): Expr {
        var expr = parsePrimary()
        while (true) {
            when {
                matchSymbol("[") -> {
                    val index = parseExpr()
                    expectSymbol("]", "Expected ']'")
                    expr = IndexExpr(expr, index, expr.line)
                }
                matchSymbol(".") || matchSymbol("->") -> {
                    val member = expectIdent("Expected member name").lexeme
                    if (matchSymbol("(")) {
                        val args = mutableListOf<Expr>()
                        if (!checkSymbol(")")) {
                            do {
                                if (checkSymbol(")")) break
                                args.add(parseExpr())
                            } while (matchSymbol(","))
                        }
                        expectSymbol(")", "Expected ')' after arguments")
                        expr = MethodCallExpr(expr, member, args, expr.line)
                    } else {
                        expr = FieldAccessExpr(expr, member, expr.line)
                    }
                }
                (checkSymbol("++") || checkSymbol("--")) && expr is VarExpr -> {
                    val op = advance().lexeme
                    expr = PostfixExpr(expr.name, op, expr.line)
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
            TokenType.IDENT -> {
                var identTok = advance()
                if (identTok.lexeme == "std" && matchSymbol("::")) {
                    identTok = expectIdent("Expected identifier after 'std::'")
                }
                when (identTok.lexeme) {
                    "true" -> BoolLit(true, identTok.line)
                    "false" -> BoolLit(false, identTok.line)
                    "null", "nullptr", "NULL" -> NullLit(identTok.line)
                    "new" -> parseNewExpr(identTok.line)
                    else -> {
                        if (matchSymbol("(")) {
                            val args = mutableListOf<Expr>()
                            if (!checkSymbol(")")) {
                                do {
                                    if (checkSymbol(")")) break
                                    args.add(parseExpr())
                                } while (matchSymbol(","))
                            }
                            expectSymbol(")", "Expected ')' after arguments")
                            CallExpr(identTok.lexeme, args, identTok.line)
                        } else {
                            VarExpr(identTok.lexeme, identTok.line)
                        }
                    }
                }
            }
            TokenType.SYMBOL -> when (tok.lexeme) {
                "(" -> {
                    advance()
                    val inner = parseExpr()
                    expectSymbol(")", "Expected ')'")
                    inner
                }
                "{" -> {
                    advance()
                    val elems = mutableListOf<Expr>()
                    if (!checkSymbol("}")) {
                        do {
                            if (checkSymbol("}")) break
                            elems.add(parseInitializerExpr())
                        } while (matchSymbol(","))
                    }
                    expectSymbol("}", "Expected '}'")
                    ListLit(elems, tok.line)
                }
                else -> throw ParseException(tok.line, tok.column, "Unexpected symbol '${tok.lexeme}'")
            }
            else -> throw ParseException(tok.line, tok.column, "Unexpected token '${tok.lexeme}'")
        }
    }

    private fun parseNewExpr(line: Int): Expr {
        val typeName = expectIdent("Expected type after 'new'").lexeme
        if (matchSymbol("<")) {
            while (!isAtEnd() && !checkSymbol(">")) advance()
            expectSymbol(">", "Expected '>'")
        }
        return if (matchSymbol("[")) {
            val size1 = parseExpr()
            expectSymbol("]", "Expected ']' after array size")
            val size2 = if (matchSymbol("[")) {
                val s2 = parseExpr()
                expectSymbol("]", "Expected ']' after second dimension")
                s2
            } else null
            NewArrayExpr(typeName, size1, size2, line)
        } else if (typeName in primitiveTypes && typeName != "Scanner" && typeName != "ArrayList") {
            val init = if (matchSymbol("(")) {
                val e = if (!checkSymbol(")")) parseExpr() else null
                expectSymbol(")", "Expected ')'")
                e
            } else null
            NewPrimitiveExpr(typeName, init, line)
        } else {
            expectSymbol("(", "Expected '(' after class name")
            val args = mutableListOf<Expr>()
            if (!checkSymbol(")")) {
                do {
                    if (checkSymbol(")")) break
                    args.add(parseExpr())
                } while (matchSymbol(","))
            }
            expectSymbol(")", "Expected ')'")
            NewObjectExpr(typeName, args, isHeapAllocated = true, line = line)
        }
    }

    private fun skipUntilSemicolon() {
        while (!isAtEnd() && !checkSymbol(";")) advance()
        matchSymbol(";")
    }

    private fun isAtEnd(): Boolean = peek().type == TokenType.EOF
    private fun peek(): Token = tokens[idx.coerceAtMost(tokens.lastIndex)]
    private fun peekNext(): Token = tokens[(idx + 1).coerceAtMost(tokens.lastIndex)]
    private fun peekAt(offset: Int): Token = tokens[(idx + offset).coerceAtMost(tokens.lastIndex)]
    private fun advance(): Token {
        val t = peek()
        if (idx < tokens.lastIndex) idx++
        return t
    }

    private fun checkIdent(name: String): Boolean = peek().type == TokenType.IDENT && peek().lexeme == name
    private fun checkSymbol(sym: String): Boolean = peek().type == TokenType.SYMBOL && peek().lexeme == sym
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
    private fun expectIdent(msg: String): Token {
        if (peek().type == TokenType.IDENT) return advance()
        throw ParseException(peek().line, peek().column, msg)
    }
    private fun expectSymbol(sym: String, msg: String): Token {
        if (checkSymbol(sym)) return advance()
        throw ParseException(peek().line, peek().column, msg, "Missing '$sym'")
    }
}
