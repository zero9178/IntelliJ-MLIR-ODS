package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.BANG_OPERATORS
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.generated.psi.TableGenTemplateArgDecl
import com.github.zero9178.mlirods.language.psi.TableGenBangOperator
import com.github.zero9178.mlirods.model.IncludePaths
import com.intellij.codeInsight.lookup.impl.LookupImpl
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.openapi.application.WriteAction
import com.intellij.openapi.editor.ex.EditorSettingsExternalizable
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.testFramework.DumbModeTestUtils
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.utils.vfs.createDirectory
import com.intellij.testFramework.utils.vfs.createFile
import kotlin.collections.listOf

class CompletionTest : BasePlatformTestCase() {
    fun `test foldl completion`() = doTest(
        """
            defvar values = [1];
            defvar test = !foldl(0, <caret>, acc, i, i);
        """.trimIndent(), "values", doesNotContain = listOf("acc", "i")
    )


    fun `test foreach completion`() = doTest(
        """
            defvar values = [1];
            defvar test = !foreach(i, <caret>, i);
        """.trimIndent(), "values", doesNotContain = listOf("i")
    )

    fun `test bang operator completion`() = doTest(
        """
            defvar test = !<caret>;
        """.trimIndent(),
        "!add",
        "!eq",
        "!getdagarg",
        "!cast",
        "!cond",
        "!filter",
        "!foldl",
        "!foreach",
        "!sort",
        "!switch",
    )

    /**
     * Every operator with a dedicated token has to be part of [TableGenBangOperator] as well to be offered for
     * completion.
     */
    fun `test bang operator completion contains every dedicated operator`() = doTest(
        """
            defvar test = !<caret>;
        """.trimIndent(),
        *BANG_OPERATORS.types.filter { it != TableGenTypes.BANG_OPERATOR }.map { it.toString() }.toTypedArray()
    )

    fun `test bang operator completion at eof`() = doTest(
        """
            defvar test = !<caret>
        """.trimIndent(), "!add", "!cond"
    )

    fun `test bang operator completion in nested value`() = doTest(
        """
            defvar test = [1, !<caret>];
        """.trimIndent(), "!add", "!cond"
    )

    fun `test bang operator completion typing`() = doTestTyping(
        """
            defvar test = !listrem<caret>;
        """.trimIndent(), """
            defvar test = !listremove(<caret>);
        """.trimIndent()
    )

    fun `test bang operator completion keeps existing parentheses`() = doTestTyping(
        """
            defvar test = !listrem<caret>(1, 2);
        """.trimIndent(), """
            defvar test = !listremove(<caret>1, 2);
        """.trimIndent()
    )

    fun `test cast operator completion typing`() = doTestTyping(
        """
            defvar test = !cas<caret>;
        """.trimIndent(), """
            defvar test = !cast<<caret>>();
        """.trimIndent()
    )

    fun `test cast operator completion adds type argument to existing parentheses`() = doTestTyping(
        """
            defvar test = !cas<caret>(1);
        """.trimIndent(), """
            defvar test = !cast<<caret>>(1);
        """.trimIndent()
    )

    fun `test cast operator completion keeps existing type argument`() = doTestTyping(
        """
            defvar test = !cas<caret><int>(1);
        """.trimIndent(), """
            defvar test = !cast<caret><int>(1);
        """.trimIndent()
    )

    fun `test cast operator completion adds parentheses to existing type argument`() = doTestTyping(
        """
            defvar test = !cas<caret><int>;
        """.trimIndent(), """
            defvar test = !cast<int>(<caret>);
        """.trimIndent()
    )

    fun `test cast operator completion enters existing empty type argument`() = doTestTyping(
        """
            defvar test = !cas<caret><>(1);
        """.trimIndent(), """
            defvar test = !cast<<caret>>(1);
        """.trimIndent()
    )

    fun `test cast operator completion closes unbalanced type argument`() = doTestTyping(
        """
            defvar test = !cas<caret><;
        """.trimIndent(), """
            defvar test = !cast<<caret>>();
        """.trimIndent()
    )

    fun `test cast operator completion closes unbalanced type argument with parentheses`() = doTestTyping(
        """
            defvar test = !cas<caret><int(1);
        """.trimIndent(), """
            defvar test = !cast<int>(<caret>1);
        """.trimIndent()
    )

    fun `test bang operator completion allows tabbing out of parentheses`() = doTestTyping(
        """
            defvar test = !ad<caret>;
        """.trimIndent(), """
            defvar test = !add(1, 2)<caret>;
        """.trimIndent()
    ) {
        myFixture.type("1, 2")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test cast operator completion allows tabbing from type argument into parentheses`() = doTestTyping(
        """
            defvar test = !cas<caret>;
        """.trimIndent(), """
            defvar test = !cast<int>(<caret>);
        """.trimIndent()
    ) {
        myFixture.type("int")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test cast operator completion allows tabbing into existing parentheses`() = doTestTyping(
        """
            defvar test = !cas<caret>(1);
        """.trimIndent(), """
            defvar test = !cast<int>(<caret>1);
        """.trimIndent()
    ) {
        myFixture.type("int")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test cast operator completion selected with angle bracket`() = doTestSelectWithChar(
        """
            defvar test = !c<caret>;
        """.trimIndent(), "!cast", '<', """
            defvar test = !cast<<caret>>();
        """.trimIndent()
    )

    fun `test cast operator completion without automatic parentheses`() {
        val settings = EditorSettingsExternalizable.getInstance()
        val previous = settings.isInsertParenthesesAutomatically
        settings.isInsertParenthesesAutomatically = false
        try {
            doTestTyping(
                """
                    defvar test = !cas<caret>;
                """.trimIndent(), """
                    defvar test = !cast<caret>;
                """.trimIndent()
            )
        } finally {
            settings.isInsertParenthesesAutomatically = previous
        }
    }

    fun `test cast operator completion allows tabbing through both empty pairs`() = doTestTyping(
        """
            defvar test = !cas<caret>;
        """.trimIndent(), """
            defvar test = !cast<>()<caret>;
        """.trimIndent()
    ) {
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test cast operator completion allows tabbing out after writing both pairs`() = doTestTyping(
        """
            defvar test = !cas<caret>;
        """.trimIndent(), """
            defvar test = !cast<int>(1)<caret>;
        """.trimIndent()
    ) {
        myFixture.type("int")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
        myFixture.type("1")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test completion of enclosing scope only suggests prior declarations`() = doTest(
        """
            defvar before = 0;
            class C {
                int x = <caret>;
                defvar inner = 0;
            }
            defvar after = 0;
        """.trimIndent(), "before", doesNotContain = listOf("after", "inner")
    )

    fun `test def of nested scope is suggested exactly once`() {
        myFixture.configureByText(
            "test.td", """
            def Outer;
            foreach i = [1] in {
                def Inner;
            }
            defvar v = <caret>;
        """.trimIndent()
        )

        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        // 'Inner' is not part of any scope enclosing the caret but is a record of the file nevertheless.
        assertEquals(1, collection.count { it == "Inner" })
        assertEquals(1, collection.count { it == "Outer" })
    }

    fun `test shadowed declaration of same file is not suggested`() {
        myFixture.configureByText(
            "test.td", """
            def x;
            class C<int x> {
                int y = <caret>;
            }
        """.trimIndent()
        )

        myFixture.completeBasic()
        val elements = requireNotNull(myFixture.lookupElements).filter { it.lookupString == "x" }
        // The template argument shadows the 'def' of the file.
        assertInstanceOf(elements.single().psiElement, TableGenTemplateArgDecl::class.java)
    }

    fun `test shadowed declaration of included file is not suggested`() {
        val otherTD = myFixture.addFileToProject(
            "other.td", """
            def x;
        """.trimIndent()
        )
        val testTD = myFixture.addFileToProject(
            "test.td", """
            include "other.td"
            class C<int x> {
                int y = <caret>;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                testTD.virtualFile to IncludePaths(listOf(otherTD.virtualFile.parent))
            )
        )

        myFixture.configureFromExistingVirtualFile(testTD.virtualFile)
        myFixture.completeBasic()
        val elements = requireNotNull(myFixture.lookupElements).filter { it.lookupString == "x" }
        // The template argument shadows the 'def' of the included file.
        assertInstanceOf(elements.single().psiElement, TableGenTemplateArgDecl::class.java)
    }

    fun `test dumb identifier completion suggests enclosing scopes`() = doDumbTest(
        """
            defvar before = 0;
            class C<int x> {
                int y = <caret>;
            }
        """.trimIndent(), "before", "x"
    )

    fun `test field access lookup`() = doTest(
        """
            defvar v = 0;
            
            class B {
                int j = 0;
            }
            
            defvar l = B<>.<caret>
        """.trimIndent(), "j"
    )

    fun `test let field lookup`() = doTest(
        """
            defvar v = 0;
            
            class B {
                int j = 0;
            }
            
            class C : B {
                let <caret>
            }
        """.trimIndent(), "j"
    )

    fun `test field cross file access lookup`() = doCrossFileTestTyping(
        """
            class B {
                int j = 0;
            }
        """.trimIndent(), """
            include "other.td"
                
            defvar l = B<>.<caret>
        """.trimIndent(), """
            include "other.td"
                
            defvar l = B<>.j<caret>
        """.trimIndent()
    )

    fun `test include directory completion`() {
        val testTD = myFixture.createFile(
            "test.td", """
            include "<caret>"
        """.trimIndent()
        )
        var directory = testTD.parent
        directory = WriteAction.computeAndWait<VirtualFile, Throwable> {
            directory.createDirectory("subdir").apply {
                createDirectory("to-complete").apply {
                    createDirectory("second-to-complete")
                }
            }
        }

        installCompileCommands(
            project, mapOf(
                testTD to IncludePaths(listOf(directory))
            )
        )
        myFixture.configureFromExistingVirtualFile(testTD)

        myFixture.completeBasic()
        assertSameElements(
            requireNotNull(myFixture.lookupElementStrings), "to-complete"
        )
        myFixture.type('\t')
        myFixture.checkResult(
            """
            include "to-complete/<caret>"
        """.trimIndent()
        )

        myFixture.type('/')
        myFixture.editor.caretModel.moveCaretRelatively(-1, 0, false, false, false)
        myFixture.completeBasic()
        assertSameElements(
            requireNotNull(myFixture.lookupElementStrings), "second-to-complete"
        )
        myFixture.type('\t')
        myFixture.checkResult(
            """
            include "to-complete/second-to-complete/<caret>"
        """.trimIndent()
        )
    }

    fun `test include file completion`() {
        val testTD = myFixture.createFile(
            "test.td", """
            include "<caret>"
        """.trimIndent()
        )
        var directory = testTD.parent
        directory = WriteAction.computeAndWait<VirtualFile, Throwable> {
            directory.createDirectory("subdir").apply {
                createFile("to-complete.td")
            }
        }

        installCompileCommands(
            project, mapOf(
                testTD to IncludePaths(listOf(directory))
            )
        )
        myFixture.configureFromExistingVirtualFile(testTD)

        myFixture.completeBasic()
        assertSameElements(
            requireNotNull(myFixture.lookupElementStrings), "to-complete.td"
        )
        myFixture.type('\t')

        myFixture.checkResult(
            """
            include "to-complete.td<caret>"
        """.trimIndent()
        )
    }

    fun `test dumb class completion`() {
        doDumbTest(
            """
            class A;
            
            class B<<caret>
        """.trimIndent(),
            "A",
            "bit",
            "int",
            "string",
            "dag",
            "code",
            "list",
            "bits",
        )

        doDumbTest(
            """
            class A;
            
            class B {
                <caret>
            }
        """.trimIndent(),
            "A",
            "bit",
            "int",
            "string",
            "dag",
            "code",
            "list",
            "bits",
            "assert",
            "let",
            "defvar",
        )


        doDumbTest(
            """
            class A;
            
            class B : <caret>
        """.trimIndent(), "A", doesNotContain = listOf("int")
        )
    }

    fun `test dumb top level completion`() = doDumbTest(
        """
        <caret>
    """.trimIndent(),
        "assert",
        "class",
        "def",
        "defm",
        "defset",
        "deftype",
        "defvar",
        "dump",
        "foreach",
        "if",
        "include",
        "let",
        "multiclass"
    )

    fun `test list completion typing`() = doTestTyping(
        """
        class A {
            lis<caret>
        }
    """.trimIndent(), """
        class A {
            list<<caret>>
        }
        """.trimIndent()
    )

    fun `test bits completion typing`() = doTestTyping(
        """
        class A {
            bits<caret>
        }
    """.trimIndent(), """
        class A {
            bits<<caret>>
        }
        """.trimIndent()
    )

    fun `test list completion keeps existing type argument`() = doTestTyping(
        """
        class A {
            lis<caret><int> x;
        }
    """.trimIndent(), """
        class A {
            list<caret><int> x;
        }
        """.trimIndent()
    )

    fun `test list completion enters existing empty type argument`() = doTestTyping(
        """
        class A {
            lis<caret><> x;
        }
    """.trimIndent(), """
        class A {
            list<<caret>> x;
        }
        """.trimIndent()
    )

    fun `test list completion allows tabbing out of type argument`() = doTestTyping(
        """
        class A {
            lis<caret>
        }
    """.trimIndent(), """
        class A {
            list<int><caret>
        }
        """.trimIndent()
    ) {
        myFixture.type("int")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }

    fun `test bits completion selected with angle bracket`() = doTestSelectWithChar(
        """
        class A {
            bit<caret>
        }
    """.trimIndent(), "bits", '<', """
        class A {
            bits<<caret>>
        }
        """.trimIndent()
    )

    fun `test space after field`() = doTestTyping(
        """
        class A {
            int<caret>
        }
        """.trimIndent(), """
        class A {
            int <caret>
        }
        """.trimIndent()
    )

    fun `test space after template arg`() = doTestTyping(
        """
        class A<int<caret>
        """.trimIndent(), """
        class A<int <caret>
        """.trimIndent()
    )

    fun `test space after defset`() = doTestTyping(
        """
        defset int<caret>
        """.trimIndent(), """
        defset int <caret>
        """.trimIndent()
    )

    fun `test class angled brackets`() {
        doTestTyping(
            """
            class ALong<int i>;
            
            def : A<caret>;
        """.trimIndent(), """
            class ALong<int i>;
            
            def : ALong<<caret>>;
        """.trimIndent()
        )

        doTestTyping(
            """
            class ALong<int i>;
            
            def {
                list<A<caret>> l;
            }
        """.trimIndent(), """
            class ALong<int i>;
            
            def {
                list<ALong<caret>> l;
            }
        """.trimIndent()
        )

        doTestTyping(
            """
            class BLong;
            defvar v = [B<caret>];
        """.trimIndent(), """
            class BLong;
            defvar v = [BLong<><caret>];
        """.trimIndent()
        )

        doTestTyping(
            """
            class BLong;
            defvar v = [B<caret><>];
        """.trimIndent(), """
            class BLong;
            defvar v = [BLong<caret><>];
        """.trimIndent()
        )
    }

    // A class cannot derive from itself, neither by its definition's nor by its forward declaration's name.
    fun `test class completion in parent list excludes own class`() = doTest(
        """
            class ALong;
            class AShort;
            class AFwd;
            class AFwd : A<caret>;
        """.trimIndent(), "ALong", "AShort", doesNotContain = listOf("AFwd")
    )

    fun `test class completion in parent list excludes own class without forward declaration`() = doTest(
        """
            class ALong;
            class AShort;
            class AOther : A<caret>;
        """.trimIndent(), "ALong", "AShort", doesNotContain = listOf("AOther")
    )

    fun `test class completion in parent list excludes own class declared in included file`() {
        myFixture.addFileToProject(
            "other.td", """
            class ALong;
            class AShort;
            class AFwd;
        """.trimIndent()
        )
        val testTD = myFixture.configureByText(
            "test.td", """
            include "other.td"
            class AFwd : A<caret>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(testTD.virtualFile to IncludePaths(listOf(testTD.virtualFile.parent)))
        )

        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        assertContainsElements(collection, "ALong", "AShort")
        assertDoesntContain(collection, "AFwd")
    }

    // Only its parent list is before the class is usable, its body may name it.
    fun `test class completion in own body includes own class`() = doTest(
        """
            class ALong;
            class AOther {
                A<caret> x = ?;
            }
        """.trimIndent(), "ALong", "AOther"
    )

    fun `test class completion enters existing empty brackets`() = doTestTyping(
        """
            class ALong<int i>;

            def : A<caret><>;
        """.trimIndent(), """
            class ALong<int i>;

            def : ALong<<caret>>;
        """.trimIndent()
    )

    fun `test class completion selected with angle bracket`() = doTestSelectWithChar(
        """
            class ALong<int i>;
            class AOther<int i>;

            def : A<caret>;
        """.trimIndent(), "ALong", '<', """
            class ALong<int i>;
            class AOther<int i>;

            def : ALong<<caret>>;
        """.trimIndent()
    )

    fun `test class completion allows tabbing out of brackets`() = doTestTyping(
        """
            class ALong<int i>;

            def : A<caret>;
        """.trimIndent(), """
            class ALong<int i>;

            def : ALong<1><caret>;
        """.trimIndent()
    ) {
        myFixture.type("1")
        myFixture.performEditorAction(IdeActions.ACTION_BRACE_OR_QUOTE_OUT)
    }


    /**
     * Only the automatic popup is suppressed while an integer literal may be being typed; explicitly asking for
     * completion still offers the identifiers starting with the digits.
     */
    fun `test explicit completion after digits`() = doTest(
        """
            def 123abc;
            def 123def;
            defvar l = 1<caret>;
        """.trimIndent(), "123abc", "123def"
    )

    fun `test class cross file access lookup`() = doCrossFileTestTyping(
        """
            class BLong;
        """.trimIndent(), """
            include "other.td"
            defvar l = B<caret>;
        """.trimIndent(), """
            include "other.td"
            defvar l = BLong<><caret>;
        """.trimIndent()
    )

    fun `test def cross file access lookup`() = doCrossFileTestTyping(
        """
            def BLong;
        """.trimIndent(), """
            include "other.td"
            defvar l = B<caret>;
        """.trimIndent(), """
            include "other.td"
            defvar l = BLong<caret>;
        """.trimIndent()
    )

    fun `test defvar cross file access lookup`() = doCrossFileTestTyping(
        """
            defvar BLong = 0;
        """.trimIndent(), """
            include "other.td"
            defvar l = B<caret>;
        """.trimIndent(), """
            include "other.td"
            defvar l = BLong<caret>;
        """.trimIndent()
    )

    fun `test cross file lookup only suggests what precedes the caret`() {
        myFixture.addFileToProject(
            "before.td", """
            class ClassBefore;
            def DefBefore;
        """.trimIndent()
        )
        myFixture.addFileToProject(
            "after.td", """
            class ClassAfter;
            def DefAfter;
        """.trimIndent()
        )
        val testTD = myFixture.addFileToProject(
            "test.td", """
            include "before.td"
            defvar v = <caret>;
            include "after.td"
        """.trimIndent()
        )
        val rootTD = myFixture.addFileToProject(
            "root.td", """
            def DefIncluderBefore;
            include "test.td"
            def DefIncluderAfter;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                rootTD.virtualFile to IncludePaths(listOf(rootTD.virtualFile.parent))
            )
        )

        myFixture.configureFromExistingVirtualFile(testTD.virtualFile)
        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        assertContainsElements(collection, "ClassBefore", "DefBefore", "DefIncluderBefore")
        assertDoesntContain(collection, "ClassAfter", "DefAfter", "DefIncluderAfter")
    }

    fun `test right operand of paste only suggests local variables`() = doTest(
        """
            defvar globalVar = "g";
            def globalDef;
            multiclass M<string arg> {
                defvar localVar = "l";
                def _ # <caret>;
            }
        """.trimIndent(), "arg", "localVar", doesNotContain = listOf("globalVar", "globalDef")
    )

    fun `test right operand of list concatenation suggests globals`() = doTest(
        """
            defvar globalVar = [1];
            defvar other = [2];
            defvar l = [3] # <caret>;
        """.trimIndent(), "globalVar", "other"
    )

    fun `test first name of defm only suggests multiclasses`() = doTest(
        """
            class C;
            def D;
            multiclass MBefore { def a; }
            defm : <caret>;
            multiclass MAfter { def a; }
        """.trimIndent(), "MBefore", doesNotContain = listOf("C", "D", "MAfter")
    )

    fun `test later name of defm suggests multiclasses and classes`() = doTest(
        """
            class C;
            multiclass M { def a; }
            defm : M, <caret>;
        """.trimIndent(), "M", "C"
    )

    fun `test name of defm following a class only suggests classes`() = doTest(
        """
            class C;
            class C2;
            multiclass M { def a; }
            defm : M, C, <caret>;
        """.trimIndent(), "C", "C2", doesNotContain = listOf("M")
    )

    fun `test parent of multiclass only suggests multiclasses`() = doTest(
        """
            class C;
            multiclass M { def a; }
            multiclass N : M, <caret>;
        """.trimIndent(), "M", doesNotContain = listOf("C")
    )

    fun `test multiclass is not suggested in its own parent list`() = doTest(
        """
            multiclass MBefore { def a; }
            multiclass MSelf : <caret>;
        """.trimIndent(), "MBefore", doesNotContain = listOf("MSelf")
    )

    fun `test multiclass is suggested for a defm within its own body`() = doTest(
        """
            multiclass MSelf {
                def a;
                defm : <caret>;
            }
        """.trimIndent(), "MSelf"
    )

    fun `test multiclass angled brackets`() {
        doTestTyping(
            """
            multiclass MLong<int i> { def a; }
            defm : M<caret>;
        """.trimIndent(), """
            multiclass MLong<int i> { def a; }
            defm : MLong<<caret>>;
        """.trimIndent()
        )

        doTestTyping(
            """
            multiclass NLong { def a; }
            defm : N<caret>;
        """.trimIndent(), """
            multiclass NLong { def a; }
            defm : NLong<caret>;
        """.trimIndent()
        )
    }

    fun `test multiclass cross file access lookup`() = doCrossFileTestTyping(
        """
            multiclass MLong { def a; }
        """.trimIndent(), """
            include "other.td"
            defm : M<caret>;
        """.trimIndent(), """
            include "other.td"
            defm : MLong<caret>;
        """.trimIndent()
    )

    fun `test cross file multiclass lookup only suggests what precedes the caret`() {
        myFixture.addFileToProject(
            "before.td", """
            multiclass MBefore { def a; }
        """.trimIndent()
        )
        myFixture.addFileToProject(
            "after.td", """
            multiclass MAfter { def a; }
        """.trimIndent()
        )
        val testTD = myFixture.addFileToProject(
            "test.td", """
            include "before.td"
            defm : <caret>;
            include "after.td"
        """.trimIndent()
        )
        val rootTD = myFixture.addFileToProject(
            "root.td", """
            multiclass MIncluderBefore { def a; }
            include "test.td"
            multiclass MIncluderAfter { def a; }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                rootTD.virtualFile to IncludePaths(listOf(rootTD.virtualFile.parent))
            )
        )

        myFixture.configureFromExistingVirtualFile(testTD.virtualFile)
        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        assertContainsElements(collection, "MBefore", "MIncluderBefore")
        assertDoesntContain(collection, "MAfter", "MIncluderAfter")
    }

    fun `test name of defm following a class of another file only suggests classes`() {
        myFixture.addFileToProject(
            "classes.td", """
            class C;
            class C2;
        """.trimIndent()
        )
        val testTD = myFixture.addFileToProject(
            "test.td", """
            include "classes.td"
            multiclass M { def a; }
            multiclass MOther { def a; }
            defm : M, C, <caret>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                testTD.virtualFile to IncludePaths(listOf(testTD.virtualFile.parent))
            )
        )

        myFixture.configureFromExistingVirtualFile(testTD.virtualFile)
        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        assertContainsElements(collection, "C2")
        assertDoesntContain(collection, "M", "MOther")
    }

    fun `test deftype completion in type`() = doTestTyping(
        """
            deftype AliasLong = int;
            class A {
                Alias<caret>
            }
        """.trimIndent(), """
            deftype AliasLong = int;
            class A {
                AliasLong<caret>
            }
        """.trimIndent()
    )

    fun `test deftype completion in deftype`() = doTestTyping(
        """
            deftype AliasLong = int;
            deftype Other = Alias<caret>;
        """.trimIndent(), """
            deftype AliasLong = int;
            deftype Other = AliasLong<caret>;
        """.trimIndent()
    )

    // An alias is only defined once its type is parsed, which is why the other one is inserted without a lookup being
    // shown.
    fun `test deftype completion does not suggest the alias itself`() = doTestTyping(
        """
            deftype AliasLong = int;
            deftype AliasOther = Alias<caret>;
        """.trimIndent(), """
            deftype AliasLong = int;
            deftype AliasOther = AliasLong<caret>;
        """.trimIndent()
    )

    fun `test deftype completion within the same block`() = doTestTyping(
        """
            class A { int x; }
            let x = 1 in {
                deftype AliasLong = int;
                class C : A {
                    Alias<caret>
                }
            }
        """.trimIndent(), """
            class A { int x; }
            let x = 1 in {
                deftype AliasLong = int;
                class C : A {
                    AliasLong<caret>
                }
            }
        """.trimIndent()
    )

    fun `test class completion within the same block`() = doTestTyping(
        """
            class A { int x; }
            let x = 1 in {
                class ALong : A;
                class B : AL<caret>;
            }
        """.trimIndent(), """
            class A { int x; }
            let x = 1 in {
                class ALong : A;
                class B : ALong<caret>;
            }
        """.trimIndent()
    )

    // Only the class preceding the caret is suggested, which is why it is inserted without a lookup being shown.
    fun `test class completion in statement without scope`() = doTestTyping(
        """
            class ALong;
            def d : ALong;
            assert !isa<A<caret>>(d), "";
            class AOther;
        """.trimIndent(), """
            class ALong;
            def d : ALong;
            assert !isa<ALong<caret>>(d), "";
            class AOther;
        """.trimIndent()
    )

    fun `test deftype completion only suggests what precedes the caret`() = doTest(
        """
            class A {
                Alias<caret>
            }
            deftype AliasLong = int;
        """.trimIndent(), doesNotContain = listOf("AliasLong")
    )

    fun `test deftype completion not in value`() = doTest(
        """
            deftype AliasLong = int;
            defvar l = Alias<caret>;
        """.trimIndent(), doesNotContain = listOf("AliasLong")
    )

    fun `test deftype cross file access lookup`() = doCrossFileTestTyping(
        """
            deftype AliasLong = int;
        """.trimIndent(), """
            include "other.td"
            class A {
                Alias<caret>
            }
        """.trimIndent(), """
            include "other.td"
            class A {
                AliasLong<caret>
            }
        """.trimIndent()
    )

    private fun doTest(source: String, vararg expected: String, doesNotContain: List<String> = emptyList()) {
        myFixture.configureByText(
            "test.td", source
        )


        myFixture.completeBasic()
        val collection = requireNotNull(myFixture.lookupElementStrings)
        assertContainsElements(collection, *expected)
        assertDoesntContain(collection, doesNotContain)
    }

    private fun doTestTyping(source: String, expectedText: String, afterCompletion: () -> Unit = {}) {
        myFixture.configureByText(
            "test.td", source
        )

        myFixture.completeBasicAllCarets(null)
        afterCompletion()
        myFixture.checkResult(expectedText)
    }

    /**
     * Completes at the caret in [source], selecting [lookupString] from the lookup by typing [completionChar].
     */
    private fun doTestSelectWithChar(
        source: String, lookupString: String, completionChar: Char, expectedText: String
    ) {
        myFixture.configureByText(
            "test.td", source
        )

        myFixture.completeBasic()
        val lookup = myFixture.lookup as LookupImpl
        lookup.currentItem = myFixture.lookupElements!!.first { it.lookupString == lookupString }
        myFixture.finishLookup(completionChar)
        myFixture.checkResult(expectedText)
    }

    private fun doCrossFileTestTyping(otherTD: String, source: String, expectedText: String) {
        val otherTD = myFixture.configureByText(
            "other.td", otherTD
        )

        val testTD = myFixture.configureByText(
            "test.td", source
        )
        installCompileCommands(
            project, mapOf(
                testTD.virtualFile to IncludePaths(listOf(otherTD.virtualFile.parent))
            )
        )

        myFixture.completeBasicAllCarets(null, '\t')
        myFixture.checkResult(expectedText)
    }

    private fun doDumbTest(source: String, vararg expected: String, doesNotContain: List<String> = emptyList()) =
        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            doTest(source, *expected, doesNotContain = doesNotContain)
        }
}