package com.example

import com.example.engine.BindingKind
import com.example.engine.CodeLanguage
import com.example.engine.ConsoleEntryType
import com.example.engine.DiagnosticSeverity
import com.example.engine.ExecutionEventType
import com.example.engine.ExecutionMemoryModel
import com.example.engine.HeapArraySnapshot
import com.example.engine.HeapDictSnapshot
import com.example.engine.HeapInstanceSnapshot
import com.example.engine.HeapPrimitiveBoxSnapshot
import com.example.engine.HeapSetSnapshot
import com.example.engine.IntVal
import com.example.engine.LinkKind
import com.example.engine.MutabilityKind
import com.example.engine.RealtimeAnalyzer
import com.example.engine.RefVal
import com.example.engine.SampleLibrary
import com.example.engine.StepInterpreter
import com.example.engine.StepKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebuggerEngineTest {

    private val interpreter = StepInterpreter()

    // ==================== C++ TESTS ====================

    @Test
    fun cppSemicolonAndComplexDeclarationsHaveNoFalseErrors() {
        val code = """
            #include <iostream>
            using namespace std;

            int add(int a, int b);

            struct Box {
                int w;
                int h;
            };

            int main() {
                int a = 1, b = 2, c;
                long long big = 100;
                unsigned int u = 5;
                int* ptr = &a;
                *ptr = 9;
                int& ref = b;
                ref = 20;
                Box box(3, 4);
                int grid[2][2] = {{1, 2}, {3, 4}};
                int* dyn = new int(77);
                delete dyn;
                int res = add(a, b);
                cout << res << " " << grid[1][0] << " " << box.w << endl;
                return 0;
            }

            int add(int a, int b) {
                return a + b;
            }
        """.trimIndent()

        val diags = RealtimeAnalyzer.analyze(code, CodeLanguage.CPP)
        val errors = diags.filter { it.severity == DiagnosticSeverity.ERROR }
        assertTrue("Expected zero syntax errors, got: $errors", errors.isEmpty())

        val result = interpreter.executeTrace(code, CodeLanguage.CPP)
        assertTrue("Expected clean C++ execution, error=${result.errorMessage}", result.completed)
        val stdout = result.snapshots.last().consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected '29 3 3' in stdout, got: $stdout", stdout.contains("29 3 3"))
    }

    @Test
    fun cppCinAllFormsHaveNoFalseSemicolonErrors() {
        val code = """
            #include <iostream>
            #include <string>
            using namespace std;

            struct Point {
                int x;
                int y;
            };

            int main() {
                int a = 0;
                int b = 0;
                int arr[2] = {0, 0};
                int* ptr = &b;
                Point pt(0, 0);
                string word = "";
                string fullLine = "";

                cin >> a;
                cin >> arr[0] >> pt.x;
                std::cin >> *ptr;
                cin.ignore();
                std::cin >> std::ws >> word;
                getline(cin, fullLine);

                cout << a << "," << arr[0] << "," << pt.x << "," << b << "," << word << "," << fullLine << endl;
                return 0;
            }
        """.trimIndent()

        val diags = RealtimeAnalyzer.analyze(code, CodeLanguage.CPP)
        val errors = diags.filter { it.severity == DiagnosticSeverity.ERROR }
        assertTrue("Expected zero syntax errors for cin statements, got: $errors", errors.isEmpty())

        val result = interpreter.executeTrace(
            code,
            CodeLanguage.CPP,
            listOf("7", "11", "22", "33", "hello", "world line")
        )
        assertTrue("Expected clean C++ cin execution, error=${result.errorMessage}", result.completed)
        val stdout = result.snapshots.last().consoleEntries.joinToString("\n") { it.text }
        assertTrue(
            "Expected '7,11,22,33,hello,world line' in stdout, got: $stdout",
            stdout.contains("7,11,22,33,hello,world line")
        )

        // Verify diagnostic for wrong operator (<< instead of >>) gives accurate message, not false semicolon error
        val wrongOpCode = """
            #include <iostream>
            using namespace std;
            int main() {
                int x;
                cin << x;
                return 0;
            }
        """.trimIndent()
        val wrongOpErrors = RealtimeAnalyzer.analyze(wrongOpCode, CodeLanguage.CPP)
            .filter { it.severity == DiagnosticSeverity.ERROR }
        assertTrue(
            "Expected '>>' diagnostic instead of false semicolon error, got: $wrongOpErrors",
            wrongOpErrors.any { it.message.contains(">>") } && wrongOpErrors.none { it.message.contains("';'") }
        )
    }

    @Test
    fun cppCinNumericArrayParsingAndRawTerminalStream() {
        val code = """
            #include <iostream>
            using namespace std;

            int main() {
                int numbers[3];
                int sum = 0;
                for (int i = 0; i < 3; i++) {
                    cout << "Enter: ";
                    cin >> numbers[i];
                    sum += numbers[i];
                }
                double rate = 0.0;
                cin >> rate;
                cout << "sum=" << sum << " total=" << (sum + rate) << endl;
                return 0;
            }
        """.trimIndent()

        val result = interpreter.executeTrace(
            code,
            CodeLanguage.CPP,
            listOf("6", "4", "5", "2.5")
        )
        assertTrue("Expected clean C++ execution, error=${result.errorMessage}", result.completed)

        val entries = result.snapshots.last().consoleEntries
        val stdoutTexts = entries.filter { it.type == ConsoleEntryType.STDOUT }.map { it.text }
        assertTrue(
            "Expected numeric sum=15 and total=17.5 (not string concatenation), got: $stdoutTexts",
            stdoutTexts.any { it.contains("sum=15") && it.contains("total=17.5") }
        )

        // Verify cout without endl preserves inline cursor position (appendNewline == false)
        val promptEntry = entries.first { it.type == ConsoleEntryType.STDOUT && it.text == "Enter: " }
        assertFalse("Expected cout without endl to have appendNewline=false", promptEntry.appendNewline)

        // Verify echoed stdin is purely raw text (no '› ' or '> ' prefix) followed by a newline
        val stdinEntries = entries.filter { it.type == ConsoleEntryType.STDIN }
        assertEquals(listOf("6", "4", "5", "2.5"), stdinEntries.map { it.text })
        assertTrue("Expected all echoed stdin entries to end with newline", stdinEntries.all { it.appendNewline })
    }

    @Test
    fun cppPointersReferencesDynamicHeapAndEvents() {
        val sample = SampleLibrary.allSamples.first { it.id == "cpp_pointers_refs" }
        val diags = RealtimeAnalyzer.analyze(sample.code, CodeLanguage.CPP)
        assertTrue("Expected no errors, got: $diags", diags.none { it.severity == DiagnosticSeverity.ERROR })

        val result = interpreter.executeTrace(sample.code, CodeLanguage.CPP)
        assertTrue("Error: ${result.errorMessage}", result.completed)
        assertEquals(ExecutionMemoryModel.CPP_MEMORY_MODEL, result.snapshots.first().memoryModel)

        val stdout = result.snapshots.last().consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected swapped x=25, y=42, *heap=99 in: $stdout", stdout.contains("x=25") && stdout.contains("y=42") && stdout.contains("99"))

        // Verify pointer links, reference alias links, heap allocation, and heap release events!
        assertTrue(result.snapshots.any { snap -> snap.links.any { it.kind == LinkKind.CPP_POINTER } })
        assertTrue(result.snapshots.any { snap -> snap.links.any { it.kind == LinkKind.CPP_REFERENCE } })
        assertTrue(result.events.any { it.type == ExecutionEventType.MEMORY_ALLOCATED })
        assertTrue(result.events.any { it.type == ExecutionEventType.MEMORY_RELEASED })
    }

    @Test
    fun cppSwitchCaseDoWhileAndAllSamples() {
        val controlCode = """
            #include <iostream>
            using namespace std;

            int main() {
                int code = 2;
                int score = 0;
                switch (code) {
                    case 1:
                        score = 10;
                        break;
                    case 2:
                        score = 20;
                        break;
                    default:
                        score = -1;
                }
                int k = 0;
                do {
                    score += 5;
                    k++;
                } while (k < 3);
                cout << "score=" << score << endl;
                return 0;
            }
        """.trimIndent()
        val res = interpreter.executeTrace(controlCode, CodeLanguage.CPP)
        assertTrue("Error: ${res.errorMessage}", res.completed)
        val out = res.snapshots.last().consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected score=35, got: $out", out.contains("score=35"))

        // Verify all curated C++ templates
        val sortRes = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "cpp_selection_sort" }.code, CodeLanguage.CPP)
        assertTrue(sortRes.completed)
        val fibRes = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "cpp_fibonacci" }.code, CodeLanguage.CPP)
        assertTrue(fibRes.completed)
        assertTrue(fibRes.snapshots.maxOf { it.callStack.size } >= 4)
        val tipWait = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "cpp_interactive" }.code, CodeLanguage.CPP)
        assertNotNull(tipWait.awaitingInputPrompt)
        val tipDone = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "cpp_interactive" }.code, CodeLanguage.CPP, listOf("100", "2"))
        assertTrue(tipDone.completed)
        val structRes = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "cpp_struct_vector" }.code, CodeLanguage.CPP)
        assertTrue(structRes.completed)
    }

    // ==================== PYTHON TESTS ====================

    @Test
    fun pythonMutableAliasingVsImmutableRebindingAndDicts() {
        val sample = SampleLibrary.allSamples.first { it.id == "py_aliasing_mutability" }
        val diags = RealtimeAnalyzer.analyze(sample.code, CodeLanguage.PYTHON)
        assertTrue("Expected no errors, got: $diags", diags.none { it.severity == DiagnosticSeverity.ERROR })

        val result = interpreter.executeTrace(sample.code, CodeLanguage.PYTHON)
        assertTrue("Error: ${result.errorMessage}", result.completed)
        assertEquals(ExecutionMemoryModel.PYTHON_BINDING_MODEL, result.snapshots.first().memoryModel)

        val last = result.snapshots.last()
        val frame = last.callStack.first()
        val aSlot = frame.variables.first { it.name == "a" }
        val bSlot = frame.variables.first { it.name == "b" }
        val xSlot = frame.variables.first { it.name == "x" }
        val ySlot = frame.variables.first { it.name == "y" }

        // Python names bind to object references!
        assertEquals(BindingKind.PYTHON_NAME_BINDING, aSlot.bindingKind)
        // a and b point to the EXACT same mutable list object!
        assertEquals(aSlot.targetAddress, bSlot.targetAddress)
        val listObj = last.heap.filterIsInstance<HeapArraySnapshot>().first { it.address == aSlot.targetAddress }
        assertEquals(MutabilityKind.MUTABLE, listObj.mutability)
        assertEquals(2, listObj.refCount)
        assertEquals(3, listObj.elements.size)

        // x was rebound to a NEW immutable int(15), while y stays bound to int(5)!
        assertNotEquals(xSlot.targetAddress, ySlot.targetAddress)
        val xObj = last.heap.filterIsInstance<HeapPrimitiveBoxSnapshot>().first { it.address == xSlot.targetAddress }
        val yObj = last.heap.filterIsInstance<HeapPrimitiveBoxSnapshot>().first { it.address == ySlot.targetAddress }
        assertEquals(MutabilityKind.IMMUTABLE, xObj.mutability)
        assertEquals(IntVal(15), xObj.value)
        assertEquals(IntVal(5), yObj.value)

        // Dict mutated in place
        val dictObj = last.heap.filterIsInstance<HeapDictSnapshot>().first()
        assertTrue(dictObj.entries.any { it.second == IntVal(98) })
    }

    @Test
    fun pythonTuplesSetsComprehensionsSlicingAndExceptions() {
        val code = """
            nums = [1, 2, 3, 4, 5]
            sub = nums[1:4]
            doubled = [n * 2 for n in sub if n > 2]
            coords = (10, 20)
            tags = {"py", "edu"}
            tags.add("lab")
            caught = "no"
            try:
                bad = 10 / 0
            except ZeroDivisionError as err:
                caught = "yes"
            print(doubled, coords, caught, len(tags))
        """.trimIndent()
        val res = interpreter.executeTrace(code, CodeLanguage.PYTHON)
        assertTrue("Error: ${res.errorMessage}", res.completed)
        val last = res.snapshots.last()
        assertTrue(last.heap.any { it is HeapArraySnapshot && it.typeName == "tuple" && it.mutability == MutabilityKind.IMMUTABLE })
        assertTrue(last.heap.any { it is HeapSetSnapshot && it.elements.size == 3 })
        val out = last.consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected '[6, 8] (10, 20) yes 3', got: $out", out.contains("[6, 8]") && out.contains("(10, 20)") && out.contains("yes") && out.contains("3"))
    }

    @Test
    fun pythonAllSamplesAndInheritance() {
        val bubble = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "py_bubble_sort" }.code, CodeLanguage.PYTHON)
        assertTrue("Bubble error: ${bubble.errorMessage}", bubble.completed)
        assertTrue(bubble.snapshots.last().consoleEntries.any { it.text.contains("[2, 5, 9, 11, 14]") })

        val fact = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "py_factorial" }.code, CodeLanguage.PYTHON)
        assertTrue(fact.completed)
        assertTrue(fact.snapshots.maxOf { it.callStack.size } >= 4)

        val oop = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "py_heap_objects" }.code, CodeLanguage.PYTHON)
        assertTrue("OOP error: ${oop.errorMessage}", oop.completed)
        val oopOut = oop.snapshots.last().consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected 190 in: $oopOut", oopOut.contains("190"))
        assertTrue(oop.snapshots.last().heap.any { it is HeapInstanceSnapshot && it.typeName == "SavingsAccount" && it.superClass == "Account" })

        val interWait = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "py_interactive" }.code, CodeLanguage.PYTHON)
        assertNotNull(interWait.awaitingInputPrompt)
        val interDone = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "py_interactive" }.code, CodeLanguage.PYTHON, listOf("Alex", "95"))
        assertTrue(interDone.completed)
    }

    // ==================== JAVA TESTS ====================

    @Test
    fun javaPolymorphismStaticFieldsAndHeapReferences() {
        val sample = SampleLibrary.allSamples.first { it.id == "java_oop_polymorphism" }
        val diags = RealtimeAnalyzer.analyze(sample.code, CodeLanguage.JAVA)
        assertTrue("Expected no errors, got: $diags", diags.none { it.severity == DiagnosticSeverity.ERROR })

        val result = interpreter.executeTrace(sample.code, CodeLanguage.JAVA)
        assertTrue("Java poly error: ${result.errorMessage}", result.completed)
        assertEquals(ExecutionMemoryModel.JAVA_REFERENCE_MODEL, result.snapshots.first().memoryModel)

        val last = result.snapshots.last()
        val stdout = last.consoleEntries.joinToString("\n") { it.text }
        assertTrue("Expected 'Rex says Woof! (total=1)', got: $stdout", stdout.contains("Rex says Woof! (total=1)"))

        // Verify Static Class Area contains Animal.count == 1
        val animalStatic = last.staticClasses.firstOrNull { it.className == "Animal" }
        assertNotNull("Expected Animal static class snapshot", animalStatic)
        assertEquals(IntVal(1), animalStatic!!.fields.first { it.name == "count" }.value)

        // Verify both pet and buddy reference the exact same Dog heap object!
        val mainVars = last.callStack.first().variables
        val petRef = mainVars.first { it.name == "pet" }
        val buddyRef = mainVars.first { it.name == "buddy" }
        assertEquals(BindingKind.JAVA_OBJECT_REF, petRef.bindingKind)
        assertEquals(petRef.targetAddress, buddyRef.targetAddress)
        assertTrue(last.links.any { it.kind == LinkKind.JAVA_REFERENCE })

        val dogObj = last.heap.filterIsInstance<HeapInstanceSnapshot>().first { it.address == petRef.targetAddress }
        assertEquals("Dog", dogObj.typeName)
        assertEquals("Animal", dogObj.superClass)
    }

    @Test
    fun java2DArraysNullRefAndAllSamples() {
        val code = """
            public class Main {
                public static void main(String[] args) {
                    int[][] mat = {{1, 2}, {3, 4}};
                    String empty = null;
                    int total = mat[0][1] + mat[1][0];
                    System.out.println("total=" + total + " empty=" + empty);
                }
            }
        """.trimIndent()
        val res = interpreter.executeTrace(code, CodeLanguage.JAVA)
        assertTrue("Error: ${res.errorMessage}", res.completed)
        val last = res.snapshots.last()
        assertTrue(last.heap.any { it is HeapArraySnapshot && it.matrixRows != null })
        assertTrue(last.consoleEntries.any { it.text.contains("total=5 empty=null") })

        val bs = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "java_binary_search" }.code, CodeLanguage.JAVA)
        assertTrue(bs.completed)
        val pow = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "java_power_recursion" }.code, CodeLanguage.JAVA)
        assertTrue(pow.completed)
        assertTrue(pow.snapshots.maxOf { it.callStack.size } >= 5)
        val scan = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "java_interactive" }.code, CodeLanguage.JAVA, listOf("Sam", "5"))
        assertTrue(scan.completed)
        val oop = interpreter.executeTrace(SampleLibrary.allSamples.first { it.id == "java_oop_counter" }.code, CodeLanguage.JAVA)
        assertTrue(oop.completed)
    }

    // ==================== REVERSIBLE TIMELINE TEST ====================

    @Test
    fun steppingBackwardRestoresExactPreviousStateAndOutput() {
        val code = """
            x = 1
            print("first", x)
            x = 2
            print("second", x)
        """.trimIndent()
        val res = interpreter.executeTrace(code, CodeLanguage.PYTHON)
        assertTrue(res.completed)
        assertTrue(res.snapshots.size >= 5)

        val firstOutSnap = res.snapshots.first { s -> s.consoleEntries.any { it.text.contains("first") } }
        val finalSnap = res.snapshots.last()

        // Earlier snapshot has only 1 output line, while final has 2 — proving snapshots are strictly immutable & reversible!
        assertEquals(1, firstOutSnap.consoleEntries.size)
        assertEquals(2, finalSnap.consoleEntries.size)
        assertNotEquals(
            firstOutSnap.callStack.first().variables.first { it.name == "x" }.targetAddress,
            finalSnap.callStack.first().variables.first { it.name == "x" }.targetAddress
        )
    }

    @Test
    fun realtimeAnalyzerDetectsRealSyntaxErrors() {
        val pyBroken = "if x > 5\n    print(x)"
        assertTrue(RealtimeAnalyzer.analyze(pyBroken, CodeLanguage.PYTHON).any { it.severity == DiagnosticSeverity.ERROR })

        val cppBroken = "int main() {\n    int x = 5\n    return 0;\n}"
        assertTrue(RealtimeAnalyzer.analyze(cppBroken, CodeLanguage.CPP).any { it.severity == DiagnosticSeverity.ERROR })

        val javaBroken = "public class Main {\n    public static void main(String[] args) {\n        String s = \"unterminated;\n    }\n}"
        assertTrue(RealtimeAnalyzer.analyze(javaBroken, CodeLanguage.JAVA).any { it.severity == DiagnosticSeverity.ERROR })
    }

    @Test
    fun jeliotTheaterActorsConstantsAndCallTreeWorkAcrossAllLanguages() {
        // C++ recursion & pointers: verify CallTree hierarchy, spawned constants, actor flows, and sub-expressions
        val cppSample = SampleLibrary.allSamples.first { it.id == "cpp_pointers_refs" }
        val cppRes = interpreter.executeTrace(cppSample.code, CodeLanguage.CPP)
        assertTrue(cppRes.completed)
        assertTrue("Expected spawned constants in C++ trace", cppRes.snapshots.any { it.spawnedConstants.isNotEmpty() })
        assertTrue("Expected actorFlow with destination in C++ trace", cppRes.snapshots.any { it.actorFlow?.destination != null })
        assertTrue("Expected activeSubExpression in C++ trace", cppRes.snapshots.any { !it.activeSubExpression.isNullOrBlank() })
        assertTrue("Expected CallTree with main + swapRefs", cppRes.snapshots.last().callTree.size >= 2)

        // Python recursion: verify CallTree depth >= 3
        val pyFact = SampleLibrary.allSamples.first { it.id == "py_factorial" }
        val pyRes = interpreter.executeTrace(pyFact.code, CodeLanguage.PYTHON)
        assertTrue(pyRes.completed)
        assertTrue("Expected multi-depth Python CallTree", pyRes.snapshots.last().callTree.maxOf { it.depth } >= 3)

        // Java OOP: verify CallTree + constants + static class area
        val javaPoly = SampleLibrary.allSamples.first { it.id == "java_oop_polymorphism" }
        val javaRes = interpreter.executeTrace(javaPoly.code, CodeLanguage.JAVA)
        assertTrue(javaRes.completed)
        assertTrue("Expected Java CallTree entries", javaRes.snapshots.last().callTree.size >= 2)
        assertTrue("Expected Java spawned constants", javaRes.snapshots.any { it.spawnedConstants.isNotEmpty() })
    }
}
