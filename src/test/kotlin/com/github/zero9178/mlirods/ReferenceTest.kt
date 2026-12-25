package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.generated.psi.*
import com.github.zero9178.mlirods.language.psi.TableGenClassReference
import com.github.zero9178.mlirods.model.IncludePaths
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.github.zero9178.mlirods.model.TableGenIncludeGraphService
import com.intellij.openapi.application.runWriteAction
import com.intellij.openapi.command.WriteCommandAction
import com.intellij.openapi.components.service
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.psi.*
import com.intellij.psi.util.parentOfType
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import com.intellij.testFramework.utils.vfs.deleteRecursively
import org.intellij.lang.annotations.Language

class ReferenceTest : BasePlatformTestCase() {
    fun `test IncludeReference`() {
        val testFile = myFixture.copyFileToProject("test.td")
        val virtualFile = myFixture.copyFileToProject("HasCompileCommands.td")
        val targetFile = myFixture.copyFileToProject("IncludeReference.td")
        installCompileCommands(
            project, mapOf(
                virtualFile to IncludePaths(listOf(testFile.parent))
            )
        )

        myFixture.configureFromExistingVirtualFile(targetFile)
        val element = assertInstanceOf(myFixture.elementAtCaret, PsiFile::class.java)
        assertEquals(element.viewProvider.virtualFile.name, "test.td")
    }

    fun `test infinite include recursion`() = assertNull(
        resolveAcrossFiles(
            "other.td" to """include "test.td"""",
            "test.td" to """
                include "other.td"

                defvar i = <caret>a;
            """
        )
    )

    fun `test class of include before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "root.td" to """
                include "a.td"
                def : <caret>A;
            """
        )
    )

    fun `test class of include after reference`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "class A;",
            "root.td" to """
                def : <caret>A;
                include "a.td"
            """
        )
    )

    fun `test class of transitive include before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "mid.td" to """include "a.td"""",
            "root.td" to """
                include "mid.td"
                def : <caret>A;
            """
        )
    )

    fun `test class of transitive include after reference`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "class A;",
            "mid.td" to """include "a.td"""",
            "root.td" to """
                def : <caret>A;
                include "mid.td"
            """
        )
    )

    fun `test class only of includes before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "b.td" to "class A;",
            "root.td" to """
                include "a.td"
                def : <caret>A;
                include "b.td"
            """
        )
    )

    fun `test class of includer before include`() = assertResolvesToFile(
        "root.td", resolveAcrossFiles(
            "test.td" to "def : <caret>A;",
            "root.td" to """
                class A;
                include "test.td"
            """
        )
    )

    fun `test class of includer after include`() = assertNull(
        resolveAcrossFiles(
            "test.td" to "def : <caret>A;",
            "root.td" to """
                include "test.td"
                class A;
            """
        )
    )

    fun `test class of transitive includer before include`() = assertResolvesToFile(
        "root.td", resolveAcrossFiles(
            "test.td" to "def : <caret>A;",
            "mid.td" to """include "test.td"""",
            "root.td" to """
                class A;
                include "mid.td"
            """
        )
    )

    fun `test class of transitive includer after include`() = assertNull(
        resolveAcrossFiles(
            "test.td" to "def : <caret>A;",
            "mid.td" to """include "test.td"""",
            "root.td" to """
                include "mid.td"
                class A;
            """
        )
    )

    fun `test class of includer between repeated includes`() = assertNull(
        resolveAcrossFiles(
            "test.td" to "def : <caret>A;",
            "root.td" to """
                include "test.td"
                class A;
                include "test.td"
            """
        )
    )

    fun `test class of file included before`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "test.td" to "def : <caret>A;",
            "root.td" to """
                include "a.td"
                include "test.td"
            """
        )
    )

    fun `test class of file included after`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "class A;",
            "test.td" to "def : <caret>A;",
            "root.td" to """
                include "test.td"
                include "a.td"
            """
        )
    )

    fun `test class of file included by file included before`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "sibling.td" to """include "a.td"""",
            "test.td" to "def : <caret>A;",
            "root.td" to """
                include "sibling.td"
                include "test.td"
            """
        )
    )

    fun `test class of file included before despite repeated include after reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "class A;",
            "test.td" to """
                def : <caret>A;
                include "a.td"
            """,
            "root.td" to """
                include "a.td"
                include "test.td"
            """
        )
    )

    fun `test class declared before include defining it`() {
        // All statements of the class preceding the reference are found, the closest one last.
        resolveAcrossFiles(
            "a.td" to "class A { int i = 0; }",
            "root.td" to """
                class A;
                include "a.td"
                def : <caret>A;
            """
        )
        val reference = myFixture.file.findReferenceAt(myFixture.caretOffset) as PsiPolyVariantReference
        assertEquals(listOf("root.td", "a.td"), reference.multiResolve(false).map { it.element?.containingFile?.name })
    }

    fun `test class of other file without context`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "class A;",
            "test.td" to """
                include "a.td"
                def : <caret>A;
            """,
            "root.td" to ""
        )
    )

    fun `test class of file included after despite include cycle`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "class A;",
            "test.td" to """
                include "root.td"
                def : <caret>A;
            """,
            "root.td" to """
                include "test.td"
                include "a.td"
            """
        )
    )

    fun `test deftype`() {
        val element = doTestInline<TableGenDeftypeStatement>(
            """
                deftype Foo = int;
                class C {
                    <caret>Foo x;
                }
            """
        )
        assertEquals("Foo", element.name)
    }

    fun `test deftype of include before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "deftype Foo = int;",
            "root.td" to """
                include "a.td"
                class C {
                    <caret>Foo x;
                }
            """
        )
    )

    fun `test deftype after reference`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                class C {
                    <caret>Foo x;
                }
                deftype Foo = int;
            """
        )
    )

    fun `test deftype is not a class`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                deftype Foo = int;
                def : <caret>Foo;
            """
        )
    )

    // TableGen only defines an alias once it has parsed its type, so an alias never names itself.
    fun `test deftype does not refer to itself`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                deftype Foo = list<<caret>Foo>;
            """
        )
    )

    // An alias is global wherever it is defined.
    fun `test deftype within let`() {
        doTestInline<TableGenDeftypeStatement>(
            """
                let x = 1 in {
                    deftype Foo = int;
                }
                class C {
                    <caret>Foo x;
                }
            """
        )
    }

    // Type aliases live in a namespace of their own, which identifier lookup must not find even within the same scope.
    fun `test deftype is not a value`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                let x = 1 in {
                    deftype Foo = int;
                    defvar v = <caret>Foo;
                }
            """
        )
    )

    // Naming both a class and an alias is an error TableGen reports; the latest of them is assumed to be meant.
    fun `test class following a deftype of the same name`() {
        doTestInline<TableGenClassStatement>(
            """
                deftype Foo = int;
                class Foo;
                class C {
                    <caret>Foo x;
                }
            """
        )
    }

    fun `test deftype following a class of the same name`() {
        doTestInline<TableGenDeftypeStatement>(
            """
                class Foo;
                deftype Foo = int;
                class C {
                    <caret>Foo x;
                }
            """
        )
    }

    fun `test deftype of include following a class of the same name`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "deftype Foo = int;",
            "root.td" to """
                class Foo;
                include "a.td"
                class C {
                    <caret>Foo x;
                }
            """
        )
    )

    fun `test IncludeReference exception`() {
        val testFile = myFixture.copyFileToProject("test.td")
        val virtualFile = myFixture.copyFileToProject("HasCompileCommands.td", "toBeDeleted/HasCompileCommands.td")
        val targetFile = myFixture.copyFileToProject("IncludeReference.td")
        installCompileCommands(
            project, mapOf(
                targetFile to IncludePaths(listOf(virtualFile.parent, testFile.parent))
            )
        )
        runWriteAction {
            virtualFile.parent.deleteRecursively()
        }

        myFixture.configureFromExistingVirtualFile(targetFile)
        val element = assertInstanceOf(myFixture.elementAtCaret, PsiFile::class.java)
        assertEquals(element.viewProvider.virtualFile.name, "test.td")
    }

    fun `test GlobalDefResolution`() {
        val element = doTest<TableGenDefvarStatement>("test.td")
        assertEquals(element.name, "f")
        assertEquals(element.containingFile.name, "test.td")
    }

    fun `test LocalDefvarResolution`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
        assertNotNull(element.parentOfType<TableGenClassStatement>())
    }

    fun `test ClassArgResolution`() {
        val element = doTest<TableGenTemplateArgDecl>()
        assertEquals(element.name, "i")
        assertNotNull(element.parentOfType<TableGenClassStatement>())
    }

    fun `test ClassArgInheritanceResolution`() {
        val element = doTest<TableGenTemplateArgDecl>()
        assertEquals(element.name, "i")
        assertNotNull(element.parentOfType<TableGenClassStatement>())
    }

    fun `test LocalDefvarStatementResolution`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
        assertNotNull(element.parentOfType<TableGenIfBody>())
    }

    fun `test DefVarShadowingResolution`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
        assertNotNull(element.parentOfType<TableGenIfBody>())
        assertNull(element.parentOfType<TableGenIfBody>()?.parentOfType<TableGenIfBody>())
    }

    fun `test DefInIncludeResolution`() {
        val element = doTest<TableGenDefvarStatement>("test2.td", "test.td")
        assertEquals(element.name, "f")
        assertEquals(element.containingFile.name, "test2.td")
    }

    fun `test def of include before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "def A;",
            "root.td" to """
                include "a.td"
                defvar v = <caret>A;
            """
        )
    )

    fun `test def of include after reference`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "def A;",
            "root.td" to """
                defvar v = <caret>A;
                include "a.td"
            """
        )
    )

    fun `test def of includer before include`() = assertResolvesToFile(
        "root.td", resolveAcrossFiles(
            "test.td" to "defvar v = <caret>A;",
            "root.td" to """
                def A;
                include "test.td"
            """
        )
    )

    fun `test def of includer after include`() = assertNull(
        resolveAcrossFiles(
            "test.td" to "defvar v = <caret>A;",
            "root.td" to """
                include "test.td"
                def A;
            """
        )
    )

    fun `test def of file included before`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "def A;",
            "test.td" to "defvar v = <caret>A;",
            "root.td" to """
                include "a.td"
                include "test.td"
            """
        )
    )

    fun `test def of file included after`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "def A;",
            "test.td" to "defvar v = <caret>A;",
            "root.td" to """
                include "test.td"
                include "a.td"
            """
        )
    )

    fun `test ParentClassListResolution`() {
        val element = doTest<TableGenClassStatement>("ParentClassListResolution.td")
        assertEquals(element.name, "F")
    }

    fun `test ClassInstantiationResolution`() {
        val element = doTest<TableGenClassStatement>("ParentClassListResolution.td")
        assertEquals(element.name, "F")
    }

    fun `test ClassTypeResolution`() {
        val element = doTest<TableGenClassStatement>("ParentClassListResolution.td")
        assertEquals(element.name, "F")
    }

    fun `test ClassSelfTypeResolution`() {
        val element = doTest<TableGenClassStatement>("ClassSelfTypeResolution.td")
        assertEquals(element.name, "G")
    }

    fun `test class after reference`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                def : <caret>A;
                class A;
            """
        )
    )

    fun `test class within multiclass`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                multiclass M {
                  def X;
                  class A;
                }
                def : <caret>A;
            """
        )
    )

    fun `test class within foreach`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                foreach i = [0] in {
                  class A;
                }
                def : <caret>A;
            """
        )
    )

    fun `test class within if`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                if 1 then {
                  class A;
                }
                def : <caret>A;
            """
        )
    )

    fun `test class within let`() = assertResolvesToFile(
        "root.td", resolveAcrossFiles(
            "root.td" to """
                class B { int x; }
                let x = 1 in {
                  class A : B;
                }
                def : <caret>A;
            """
        )
    )

    fun `test GlobalClassInstantiationResolution`() {
        val element = doTest<TableGenClassStatement>("GlobalClassInstantiationResolution.td", "test.td")
        assertEquals(element.name, "F")
        assertEquals(element.containingFile.name, "test.td")
    }

    fun `test FieldDefResolution`() {
        val element = doTest<TableGenFieldBodyItem>()
        assertEquals(element.name, "i")
    }

    fun `test FieldDefResolutionLexical`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
    }

    fun `test FieldDefParentResolutionLexical`() {
        val element = doTest<TableGenTemplateArgDecl>()
        assertEquals(element.name, "i")
    }

    fun `test ParentClassFieldDefResolution`() {
        val element = doTest<TableGenFieldBodyItem>()
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "A")
    }

    // Like every other reference to a field, an identifier after a redefinition refers to the defining field.
    fun `test RedefinedFieldResolution`() {
        val element = doTestInline<TableGenFieldBodyItem>(
            """
            class A {
                int i = 5;
            }
            class B : A {
                int i = 6;
                int j = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "A")
    }

    fun `test FieldRedefinitionResolution`() {
        val element = doTestInline<TableGenFieldBodyItem>(
            """
            class A {
                int i = 5;
            }
            class B : A {
                int <caret>i = 6;
            }
        """.trimIndent()
        )
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "A")
    }

    fun `test GlobalFieldDefResolution`() {
        val element = doTest<TableGenFieldBodyItem>("test.td")
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "A")
        assertEquals(parentClass.containingFile.name, "test.td")
    }

    fun `test ClassTemplateArgFieldResolutionPos`() {
        val element = doTest<TableGenTemplateArgDecl>()
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "Foobar")
    }

    fun `test ClassTemplateArgFieldResolutionNeg`() {
        val element = doTest<TableGenFieldBodyItem>()
        assertEquals(element.name, "i")
        val parentClass = assertInstanceOf(element.parent, TableGenClassStatement::class.java)
        assertEquals(parentClass.name, "Bar")
    }

    fun `test LetBodyItemResolution`() {
        val element = doTest<TableGenFieldBodyItem>()
        assertEquals(element.name, "i")
    }

    fun `test FieldAccessResolution`() {
        val element = doTest<TableGenFieldBodyItem>()
        assertEquals(element.name, "i")
    }

    fun `test ForeachDefvarResolution`() {
        val element = doTest<TableGenBangOperatorDefinition>()
        assertEquals(element.name, "i")
    }

    fun `test ForeachDefvarResolutionIterable`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
    }

    fun `test ForeachDefvarResolutionIterableParent`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
    }

    fun `test FoldlIteratorDefvarResolution`() {
        val element = doTest<TableGenBangOperatorDefinition>()
        assertEquals(element.name, "i")
    }

    fun `test FoldlAccDefvarResolution`() {
        val element = doTest<TableGenBangOperatorDefinition>()
        assertEquals(element.name, "acc")
    }


    fun `test FoldlDefvarResolutionIterable`() {
        val element = doTest<TableGenDefvarStatement>()
        assertEquals(element.name, "i")
    }

    fun `test SortDefvarResolution`() {
        val element = doTestInline<TableGenBangOperatorDefinition>(
            "defvar a = !sort(i, [5], <caret>i);"
        )
        assertEquals(element.name, "i")
    }

    fun `test FilterDefvarResolution`() {
        val element = doTestInline<TableGenBangOperatorDefinition>(
            "defvar a = !filter(i, [5], <caret>i);"
        )
        assertEquals(element.name, "i")
    }

    fun `test ParentMultiClassListResolution`() {
        // The first name of a 'defm' refers to a multiclass, even if a class of the same name is visible.
        val element = doTest<TableGenMulticlassStatement>()
        assertEquals("F", element.name)
    }

    fun `test defm name following a multiclass resolves to multiclass`() {
        val element = doTestInline<TableGenMulticlassStatement>(
            """
            multiclass M { def a; }
            multiclass N { def b; }
            defm d : M, <caret>N;
        """.trimIndent()
        )
        assertEquals("N", element.name)
    }

    fun `test defm name following a multiclass resolves to class of the same name`() {
        // A name following the first one refers to a class if there is a class of that name, even if there is a
        // multiclass of the same name as well.
        val element = doTestInline<TableGenClassStatement>(
            """
            multiclass M { def a; }
            class N;
            multiclass N { def b; }
            defm d : M, <caret>N;
        """.trimIndent()
        )
        assertEquals("N", element.name)
    }

    fun `test defm names following a class refer to classes`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                multiclass M { def a; }
                class C;
                multiclass N { def b; }
                defm d : M, C, <caret>N;
            """
        )
    )

    fun `test defm name only refers to class preceding it`() {
        val element = doTestInline<TableGenMulticlassStatement>(
            """
            multiclass M { def a; }
            multiclass N { def b; }
            defm d : M, <caret>N;
            class N;
        """.trimIndent()
        )
        assertEquals("N", element.name)
    }

    fun `test multiclass parent resolves to multiclass despite class of the same name`() {
        // Unlike in a 'defm', every name of a 'multiclass' statement refers to a multiclass.
        val element = doTestInline<TableGenMulticlassStatement>(
            """
            multiclass M { def a; }
            class C;
            multiclass C { def c; }
            multiclass N : M, <caret>C;
        """.trimIndent()
        )
        assertEquals("C", element.name)
    }

    fun `test defm in multiclass resolves to multiclass`() {
        val element = doTestInline<TableGenMulticlassStatement>(
            """
            multiclass M { def a; }
            multiclass N {
                defm b : <caret>M;
            }
        """.trimIndent()
        )
        assertEquals("M", element.name)
    }

    fun `test multiclass after reference`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                defm d : <caret>M;
                multiclass M { def a; }
            """
        )
    )

    fun `test multiclass of include before reference`() = assertResolvesToFile(
        "a.td", resolveAcrossFiles(
            "a.td" to "multiclass M { def a; }",
            "root.td" to """
                include "a.td"
                defm d : <caret>M;
            """
        )
    )

    fun `test multiclass of include after reference`() = assertNull(
        resolveAcrossFiles(
            "a.td" to "multiclass M { def a; }",
            "root.td" to """
                defm d : <caret>M;
                include "a.td"
            """
        )
    )

    fun `test multiclass defined twice resolves to the last definition`() = assertResolvesToFile(
        // TableGen rejects every definition of a multiclass following the first one, but the one closest to the
        // reference is the one more likely to be meant.
        "b.td", resolveAcrossFiles(
            "a.td" to "multiclass M { def a; }",
            "b.td" to "multiclass M { def b; }",
            "root.td" to """
                include "a.td"
                include "b.td"
                defm d : <caret>M;
            """
        )
    )

    fun `test in let statement`() {
        val statement = doTestInline<TableGenDefStatement>(
            """
            class AArch64Unsupported { list<Predicate> F; }

            let F = [] in def SVE2p1Unsupported : AArch64Unsupported;

            defvar v = <caret>SVE2p1Unsupported;
        """.trimIndent()
        )
        assertEquals(statement.name, "SVE2p1Unsupported")
    }

    fun `test class decl statement`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class Instruction;

            class Instruction {
                int i = 0;
            }
            
            def : Instruction {
                let <caret>i = 5;
            }
        """.trimIndent()
        )
        assertEquals(field.fieldName, "i")
    }

    fun `test foreach statement`() {
        val iter = doTestInline<TableGenForeachIterator>(
            """
            foreach i = [0, 1, 2] in {
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals("i", iter.name)
    }

    fun `test multiclass template arg resolution`() {
        val element = doTestInline<TableGenTemplateArgDecl>(
            """
            multiclass M<int i> {
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertNotNull(element.parentOfType<TableGenMulticlassStatement>())
    }

    fun `test multiclass defvar scope resolution`() {
        val element = doTestInline<TableGenDefvarStatement>(
            """
            multiclass M {
                defvar i = 0;
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertNotNull(element.parentOfType<TableGenMulticlassStatement>())
    }

    fun `test let defvar shadows global def`() {
        val element = doTestInline<TableGenDefvarStatement>(
            """
            def i;
            let x = 1 in {
                defvar i = 0;
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertNotNull(element.parentOfType<TableGenLetStatement>())
    }

    fun `test multiclass def not referenceable`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                multiclass M {
                    def foo;
                    def bar { int x = <caret>foo; }
                }
            """
        )
    )

    fun `test multiclass def does not shadow global def`() {
        val element = doTestInline<TableGenDefStatement>(
            """
            def foo;

            multiclass M {
                def foo;
                def bar { int x = <caret>foo; }
            }
        """.trimIndent()
        )
        assertEquals("foo", element.name)
        assertNull(element.parentOfType<TableGenMulticlassStatement>())
    }

    fun `test multiclass def not in index`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                multiclass M {
                    foreach i = [0] in {
                        def foo;
                    }
                }

                defvar v = <caret>foo;
            """
        )
    )

    fun `test nested def before reference`() = assertResolvesToFile(
        "root.td", resolveAcrossFiles(
            "root.td" to """
                foreach i = [0] in {
                    def A;
                }
                defvar v = <caret>A;
            """
        )
    )

    fun `test nested def after reference`() = assertNull(
        resolveAcrossFiles(
            "root.td" to """
                defvar v = <caret>A;
                foreach i = [0] in {
                    def A;
                }
            """
        )
    )

    fun `test multiclass defvar shadows outer defvar`() {
        val element = doTestInline<TableGenDefvarStatement>(
            """
            defvar i = 0;
            multiclass M {
                defvar i = 1;
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertNotNull(element.parentOfType<TableGenMulticlassStatement>())
    }

    fun `test append let`() {
        val iter = doTestInline<TableGenFieldBodyItem>(
            """
            class F {
                list<int> i = [];

                let append <caret>i = [10];
            }
        """.trimIndent()
        )
        assertEquals("i", iter.name)
    }

    fun `test top-level let in def`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            let <caret>x = 1 in def a : C;
        """.trimIndent()
        )
        assertEquals("x", field.name)
    }

    fun `test top-level let in class`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            let <caret>x = 1 in class D : C;
        """.trimIndent()
        )
        assertEquals("C", field.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test top-level let append`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { list<int> x = []; }
            let append <caret>x = [1] in def a : C;
        """.trimIndent()
        )
        assertEquals("x", field.name)
    }

    fun `test top-level let second item`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; int y; }
            let x = 1, <caret>y = 2 in def a : C;
        """.trimIndent()
        )
        assertEquals("y", field.name)
    }

    fun `test top-level let field of transitive base`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class B { int x; }
            class C : B;
            let <caret>x = 1 in def a : C;
        """.trimIndent()
        )
        assertEquals("B", field.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test top-level let field in body is not yet known`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                let <caret>x = 1 in def a { int x; }
            """
        )
    )

    fun `test top-level let does not apply to following records`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                class C { int x; }
                let <caret>x = 1 in def a;
                def b : C;
            """
        )
    )

    fun `test top-level let same field of many records`() {
        assertEquals(
            listOf("C"), resolveAllAcrossFiles(
                "test.td" to """
                    class C { int x; }
                    let <caret>x = 1 in {
                        def a : C;
                        def b : C;
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let fields of unrelated classes`() {
        assertEquals(
            listOf("C", "D"), resolveAllAcrossFiles(
                "test.td" to """
                    class C { int x; }
                    class D { int x; }
                    let <caret>x = 1 in {
                        def a : C;
                        def b : D;
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let through nested statements`() {
        assertEquals(
            listOf("C", "D", "E", "F", "G"), resolveAllAcrossFiles(
                "test.td" to """
                    class C { int x; }
                    class D { int x; }
                    class E { int x; }
                    class F { int x; }
                    class G { int x; }
                    let <caret>x = 1 in {
                        let x = 2 in def a : C;
                        foreach i = [0] in def b#i : D;
                        if 1 then { def c : E; } else { def d : F; }
                        defset list<G> l = { def e : G; }
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let in multiclass def`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            multiclass M {
                let <caret>x = 1 in def a : C;
            }
        """.trimIndent()
        )
        assertEquals("x", field.name)
    }

    fun `test top-level let enclosing multiclass`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            let <caret>x = 1 in multiclass M {
                def a : C;
            }
        """.trimIndent()
        )
        assertEquals("x", field.name)
    }

    fun `test top-level let enclosing multiclass does not apply to its bases`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                multiclass N { def b { int x; } }
                let <caret>x = 1 in multiclass M : N;
            """
        )
    )

    fun `test top-level let of defm applies to body of def`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            multiclass M { def b { int x; } }
            let <caret>x = 1 in defm a : M;
        """.trimIndent()
        )
        assertEquals("b", field.parentOfType<TableGenDefStatement>()?.name)
    }

    fun `test top-level let of defm applies to defs of base multiclass`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            multiclass N { def b { int x; } }
            multiclass M : N;
            let <caret>x = 1 in defm a : M;
        """.trimIndent()
        )
        assertEquals("b", field.parentOfType<TableGenDefStatement>()?.name)
    }

    fun `test top-level let of defm applies to nested defm`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            multiclass N { def b { int x; } }
            multiclass M { defm c : N; }
            let <caret>x = 1 in defm a : M;
        """.trimIndent()
        )
        assertEquals("b", field.parentOfType<TableGenDefStatement>()?.name)
    }

    fun `test top-level let of defm applies to its classes`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            multiclass M { def b; }
            let <caret>x = 1 in defm a : M, C;
        """.trimIndent()
        )
        assertEquals("C", field.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test top-level let applies to included records`() {
        assertEquals(
            listOf("C", "D"), resolveAllAcrossFiles(
                "inc.td" to """
                    def a : C;
                    defset list<D> l = { def b : D; }
                """,
                "root.td" to """
                    class C { int x; }
                    class D { int x; }
                    let <caret>x = 1 in {
                        include "inc.td"
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let sees class defined within its body`() {
        // 'a' sees only the declaration of 'X', 'b' its definition.
        assertEquals(
            listOf("X"), resolveAllAcrossFiles(
                "test.td" to """
                    class X;
                    let <caret>x = 1 in {
                        def a : X;
                        class X { int x; }
                        def b : X;
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let sees class included within its body`() {
        assertEquals(
            listOf("X"), resolveAllAcrossFiles(
                "inc.td" to """
                    class X { int x; }
                """,
                "root.td" to """
                    class X;
                    let <caret>x = 1 in {
                        def a : X;
                        include "inc.td"
                        def b : X;
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let sees class defined within nested let`() {
        assertEquals(
            listOf("X"), resolveAllAcrossFiles(
                "test.td" to """
                    class X;
                    let <caret>x = 1 in {
                        def a : X;
                        let y = 2 in class X { int x; }
                        def b : X;
                    }
                """
            ).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let of defm applies to bodies of all multiclass defs`() {
        assertEquals(
            listOf("a", "b"), resolveAllAcrossFiles(
                "test.td" to """
                    multiclass M {
                        def a { int x; }
                        def b { int x; }
                    }
                    let <caret>x = 1 in defm m : M;
                """
            ).map { it.parentOfType<TableGenDefStatement>()?.name }
        )
    }

    fun `test top-level let of defm of multiclass deriving from itself`() {
        val field = doTestInline<TableGenFieldBodyItem>(
            """
            class C { int x; }
            multiclass M : M { def a : C; }
            let <caret>x = 1 in defm m : M;
        """.trimIndent()
        )
        assertEquals("C", field.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test top-level let of defm of long multiclass chain`() {
        val depth = 1000
        val chain = (1 until depth).joinToString("\n") { "multiclass M$it : M${it - 1};" }
        val reference = referenceAcrossFiles(
            "test.td" to """
                |class C { int x; }
                |multiclass M0 { def a : C; }
                |$chain
                |let <caret>x = 1 in defm m : M${depth - 1};
            """.trimMargin()
        )
        assertEquals(
            listOf("C"), resolveAllOnSmallStack(reference).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let of long class chain`() {
        val depth = 1000
        val chain = (1 until depth).joinToString("\n") { "class C$it : C${it - 1};" }
        val reference = referenceAcrossFiles(
            "test.td" to """
                |class C0 { int x; }
                |$chain
                |let <caret>x = 1 in def a : C${depth - 1};
            """.trimMargin()
        )
        assertEquals(
            listOf("C0"), resolveAllOnSmallStack(reference).map { it.parentOfType<TableGenClassStatement>()?.name }
        )
    }

    fun `test top-level let applies to nothing on an include cycle`() {
        // TableGen pastes 'inc.td' into itself until it fails on 'a' being redefined.
        assertEquals(
            emptyList<PsiElement>(), resolveAllAcrossFiles(
                "inc.td" to """
                    def a : C;
                    include "inc.td"
                """,
                "root.td" to """
                    class C { int x; }
                    let <caret>x = 1 in {
                        include "inc.td"
                    }
                """
            )
        )
    }

    fun `test top-level let after adding record to its body`() {
        val names = { reference: PsiReference? ->
            reference.resolveAll().map { it.parentOfType<TableGenClassStatement>()?.name }
        }
        val reference = referenceAcrossFiles(
            "test.td" to """
                class C { int x; }
                class D { int x; }
                let <caret>x = 1 in {
                    def a : C;
                }
            """
        )
        assertEquals(listOf("C"), names(reference))

        val document = myFixture.getDocument(myFixture.file)
        WriteCommandAction.runWriteCommandAction(project) {
            document.insertString(document.text.indexOf("def a"), "def b : D; ")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }

        assertEquals(listOf("D", "C"), names(myFixture.file.findReferenceAt(myFixture.caretOffset)))
    }

    fun `test names of records do not refer to globals`() {
        assertNoTarget("defvar x = \"g\"; def <caret>x;")
        assertNoTarget("class A; def x : A; def <caret>x # _y : A;")
        assertNoTarget("defvar x = \"g\"; multiclass M { def a; } defm <caret>x : M;")
        assertNoTarget("defvar x = \"g\"; multiclass M { def _ # <caret>x; }")
    }

    fun `test right operand of paste does not refer to globals`() {
        assertNoTarget("defvar x = \"g\"; defvar y = \"a\" # <caret>x;")
        assertNoTarget("class A; def x : A; class B { string s = \"a\" # <caret>x; }")
        // A 'defset' does not introduce a scope.
        assertNoTarget("class A; defset list<A> s = { defvar x = \"g\"; defvar y = \"a\" # <caret>x; }")
    }

    fun `test right operand of paste refers to local variables`() {
        assertEquals(
            "\"l\"", assertTarget<TableGenDefvarStatement>(
                "defvar x = \"g\"; multiclass M { defvar x = \"l\"; def _ # <caret>x; }"
            ).valueNode?.text
        )
        assertTarget<TableGenTemplateArgDecl>("class A<string x> { string s = \"a\" # <caret>x; }")
        assertTarget<TableGenForeachIterator>("foreach x = [1] in def a # <caret>x;")
        assertTarget<TableGenBangOperatorDefinition>("defvar l = !foreach(x, [1], \"a\" # <caret>x);")
    }

    fun `test operands of paste refer to globals where not a name`() {
        assertTarget<TableGenDefvarStatement>("defvar x = \"g\"; defvar y = <caret>x # \"a\";")
        assertTarget<TableGenDefvarStatement>("defvar x = [1]; defvar y = [2] # <caret>x;")
        assertTarget<TableGenDefvarStatement>("defvar x = \"g\"; defvar y = \"a\" # !strconcat(<caret>x, \"b\");")
        assertTarget<TableGenDefvarStatement>("defvar x = \"g\"; def !strconcat(<caret>x, \"b\");")
    }

    fun `test right operand of paste does not refer to globals of includes`() = assertEmpty(
        resolveAllAcrossFiles(
            "a.td" to "defvar x = \"g\";",
            "root.td" to """
                include "a.td"
                defvar y = "a" # <caret>x;
            """
        )
    )

    private fun assertNoTarget(@Language("TableGen") source: String) =
        assertEmpty(source, resolveAllInFile(source))

    private inline fun <reified T> assertTarget(@Language("TableGen") source: String): T =
        assertInstanceOf(resolveAllInFile(source).single(), T::class.java)

    /**
     * Returns everything the reference at the caret of a file consisting of [source] resolves to. Unlike
     * [resolveAllAcrossFiles], this may be called more than once per test.
     */
    private fun resolveAllInFile(@Language("TableGen") source: String): List<PsiElement> {
        myFixture.configureByText("test.td", source)
        return myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolveAll().orEmpty()
    }

    fun `test named arg identifier resolution`() {
        val element = doTestInline<TableGenTemplateArgDecl>(
            """
            class F<int i, int j>;

            def : F<<caret>i = 0, j = 1>;
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertEquals("F", element.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test named arg identifier resolution out of order`() {
        // Named arguments resolve by name, not position.
        val element = doTestInline<TableGenTemplateArgDecl>(
            """
            class F<int i, int j>;

            def : F<j = 1, <caret>i = 0>;
        """.trimIndent()
        )
        assertEquals("i", element.name)
    }

    fun `test named arg of multiclass resolves`() {
        val element = doTestInline<TableGenTemplateArgDecl>(
            """
            multiclass M<int i, int j> {
                def a;
            }

            defm d : M<j = 1, <caret>i = 0>;
        """.trimIndent()
        )
        assertEquals("i", element.name)
        assertEquals("M", element.parentOfType<TableGenMulticlassStatement>()?.name)
    }

    // Positional arguments do not expose a UI reference.
    fun `test positional arg has no reference`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                class F<int i, int j>;

                def : F<10, <caret>20>;
            """
        )
    )

    fun `test unresolved named arg`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                class F<int i>;

                def : F<<caret>unknown = 0>;
            """
        )
    )

    fun `test ifdef resolves to define`() {
        val element = doTestInline<TableGenDefineDirective>(
            """
            #define FOO
            #ifdef <caret>FOO
            #endif
        """.trimIndent()
        )
        assertEquals("FOO", element.macroName)
    }

    fun `test ifdef resolves to define after it`() {
        // Resolution is not order-sensitive within a file: a '#define' following the '#ifdef' still resolves.
        val element = doTestInline<TableGenDefineDirective>(
            """
            #ifdef <caret>FOO
            #endif
            #define FOO
        """.trimIndent()
        )
        assertEquals("FOO", element.macroName)
    }

    fun `test ifndef resolves to define`() {
        val element = doTestInline<TableGenDefineDirective>(
            """
            #ifndef <caret>FOO
            #define FOO
            #endif
        """.trimIndent()
        )
        assertEquals("FOO", element.macroName)
    }

    fun `test ifdef resolves to define in include`() = assertResolvesToFile(
        "define.td", resolveAcrossFiles(
            "define.td" to "#define FOO",
            "test.td" to """
                #ifdef <caret>FOO
                #endif
            """,
            "root.td" to """
                include "define.td"
                include "test.td"
            """
        )
    )

    fun `test def in ifdef branch taken through define in include`() {
        val def = assertInstanceOf(
            resolveAcrossFiles(
                "config.td" to "#define FEATURE",
                "main.td" to """
                    include "config.td"
                    #ifdef FEATURE
                    def A { int v = 1; }
                    #else
                    def A { int v = 2; }
                    #endif
                    defvar x = <caret>A;
                """
            ), TableGenDefStatement::class.java
        )
        assertEquals("main.td", def.containingFile.name)
        assertEquals("def A { int v = 1; }", def.text)
    }

    fun `test def in ifdef branch not taken without define`() = assertNull(
        resolveAcrossFiles(
            "main.td" to """
                #ifdef FEATURE
                def A;
                #endif
                defvar x = <caret>A;
            """
        )
    )

    fun `test def in else branch not taken through define in include`() = assertNull(
        resolveAcrossFiles(
            "config.td" to "#define FEATURE",
            "main.td" to """
                include "config.td"
                #ifdef FEATURE
                def A;
                #else
                def B;
                #endif
                defvar x = <caret>B;
            """
        )
    )

    fun `test define in include does not take branch preceding the include`() = assertNull(
        resolveAcrossFiles(
            "config.td" to "#define FEATURE",
            "main.td" to """
                #ifdef FEATURE
                def A;
                #endif
                include "config.td"
                defvar x = <caret>A;
            """
        )
    )

    fun `test define in branch not taken does not define`() = assertNull(
        resolveAcrossFiles(
            "main.td" to """
                #ifdef OTHER
                #define FEATURE
                #endif
                #ifdef FEATURE
                def A;
                #endif
                defvar x = <caret>A;
            """
        )
    )

    fun `test def in branch of included file taken through define of includer`() {
        val def = assertInstanceOf(
            resolveAcrossFiles(
                "lib.td" to """
                    #ifdef FEATURE
                    def A { int v = 1; }
                    #else
                    def A { int v = 2; }
                    #endif
                """,
                "main.td" to """
                    #define FEATURE
                    include "lib.td"
                    defvar x = <caret>A;
                """
            ), TableGenDefStatement::class.java
        )
        assertEquals("lib.td", def.containingFile.name)
        assertEquals("def A { int v = 1; }", def.text)
    }

    fun `test field of base class in branch not taken`() = assertNull(
        resolveAcrossFiles(
            "config.td" to "#define FEATURE",
            "main.td" to """
                include "config.td"
                class P;
                class D1 { int a = 0; }
                class D2 { int b = 0; }
                class P2;
                def X : P,
                #ifdef FEATURE
                  D1,
                #else
                  D2,
                #endif
                  P2;
                defvar y = X.<caret>b;
            """
        )
    )

    fun `test field of base class in branch taken`() = assertInstanceOf(
        resolveAcrossFiles(
            "config.td" to "#define FEATURE",
            "main.td" to """
                include "config.td"
                class P;
                class D1 { int a = 0; }
                class D2 { int b = 0; }
                class P2;
                def X : P,
                #ifdef FEATURE
                  D1,
                #else
                  D2,
                #endif
                  P2;
                defvar y = X.<caret>a;
            """
        ), TableGenFieldBodyItem::class.java
    )

    fun `test field in body resolves to the one of the branch taken`() {
        val files = arrayOf(
            "config.td" to "#define FEATURE",
            "main.td" to """
                include "config.td"
                def X {
                #ifdef FEATURE
                  int a = 0;
                #else
                  int a = 1;
                #endif
                  int b = <caret>a;
                }
            """
        )
        val field = assertInstanceOf(resolveAcrossFiles(*files), TableGenFieldBodyItem::class.java)
        assertEquals("int a = 0;", field.text)
    }

    fun `test field in body resolves to the one of the else branch without define`() {
        val field = assertInstanceOf(
            resolveAcrossFiles(
                "main.td" to """
                    def X {
                    #ifdef FEATURE
                      int a = 0;
                    #else
                      int a = 1;
                    #endif
                      int b = <caret>a;
                    }
                """
            ), TableGenFieldBodyItem::class.java
        )
        assertEquals("int a = 1;", field.text)
    }

    fun `test def in ifdef branch stays taken while typing before the include defining it`() {
        myFixture.createFile("config.td", "#define FEATURE")
        val main = myFixture.createFile(
            "main.td", """
                include "config.td"
                #ifdef FEATURE
                def A;
                #endif
                defvar x = A;
            """.trimIndent()
        )
        installCompileCommands(project, mapOf(main to IncludePaths(listOf(main.parent))))

        // Configured once only: configuring the file again would write it to disk while the edit below is unsaved.
        myFixture.configureFromExistingVirtualFile(main)
        fun resolve() = myFixture.file.findReferenceAt(myFixture.file.text.lastIndexOf("A;"))?.resolve()
        assertEquals("def A;", resolve()?.text)

        // Moving the directives within the file changes nothing about what they do, neither before the include graph
        // caught up with the edit nor after.
        WriteCommandAction.runWriteCommandAction(project) {
            val document = myFixture.editor.document
            document.insertString(0, "// edit\n")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        assertEquals("def A;", resolve()?.text)
        awaitIncludeGraph(project)
        assertEquals("def A;", resolve()?.text)
    }

    fun `test def in file included only from branch not taken`() = assertNull(
        resolveAcrossFiles(
            "lib.td" to "def A;",
            "a.td" to """
                #ifdef FEATURE
                include "lib.td"
                #endif
            """,
            "main.td" to """
                include "a.td"
                defvar x = <caret>A;
            """
        )
    )

    fun `test file included in both branches is pasted in by the branch taken`() = assertResolvesToFile(
        "lib.td", resolveAcrossFiles(
            "lib.td" to "def A;",
            "main.td" to """
                #ifdef FEATURE
                include "lib.td"
                #else
                include "lib.td"
                #endif
                defvar x = <caret>A;
            """
        )
    )

    fun `test file included from branch not taken is pasted in by the later include`() = assertNull(
        resolveAcrossFiles(
            "lib.td" to "def A;",
            "a.td" to """
                #ifdef FEATURE
                include "lib.td"
                #endif
            """,
            "main.td" to """
                include "a.td"
                defvar x = <caret>A;
                include "lib.td"
            """
        )
    )

    // Regression test for a directive following the last token of a value, which used to end up within the value and
    // fail building the stubs of 'defs.td'.
    fun `test def in include with directive following a value`() = assertResolvesToFile(
        "defs.td", resolveAcrossFiles(
            "defs.td" to """
                def A;
                defvar l = [A
                #ifdef FOO
                  , A
                #endif
                ];
                def B;
            """,
            "test.td" to """
                include "defs.td"
                defvar x = <caret>B;
            """
        )
    )

    // Regression tests for a directive between the tokens of a value or type without stub children, which used to
    // fail building the stubs of 'defs.td'.
    fun `test def in include with directive within a string value`() = assertResolvesToFile(
        "defs.td", resolveAcrossFiles(
            "defs.td" to """
                defvar s = "a"
                #define FOO
                "b";
                def B;
            """,
            "test.td" to """
                include "defs.td"
                defvar x = <caret>B;
            """
        )
    )

    fun `test def in include with directive within a bits type`() = assertResolvesToFile(
        "defs.td", resolveAcrossFiles(
            "defs.td" to """
                def A {
                  bits<
                #define FOO
                  4> v = 0;
                }
                def B;
            """,
            "test.td" to """
                include "defs.td"
                defvar x = <caret>B;
            """
        )
    )

    // Note: 'llvm-tblgen' rejects a '-' separated from the integer, but its stubs must be built nevertheless.
    fun `test def in include with directive within an integer value`() = assertResolvesToFile(
        "defs.td", resolveAcrossFiles(
            "defs.td" to """
                defvar i = -
                #define FOO
                5;
                def B;
            """,
            "test.td" to """
                include "defs.td"
                defvar x = <caret>B;
            """
        )
    )

    fun `test inherited field context follows the base class`() {
        val mainVF = myFixture.createFile(
            "test.td", """
            class A {
            }
            class B : A {
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                mainVF to IncludePaths(emptyList())
            )
        )
        myFixture.configureFromExistingVirtualFile(mainVF)

        // Resolving 'i' populates the id map of 'B' while 'A' does not declare it yet.
        assertNull(myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolve())

        // Declare the field in 'A', which is outside of the subtree of 'B'.
        val document = myFixture.getDocument(myFixture.file)
        WriteCommandAction.runWriteCommandAction(project) {
            document.insertString(document.text.indexOf('{') + 1, "int i = 5;")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }

        val element = assertInstanceOf(
            myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolve(), TableGenFieldBodyItem::class.java
        )
        assertEquals("A", element.parentOfType<TableGenClassStatement>()?.name)
    }

    fun `test inherited field context of a def follows the base class`() {
        val mainVF = myFixture.createFile(
            "test.td", """
            class A {
            }
            def B : A {
                defvar v = <caret>i;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(
                mainVF to IncludePaths(emptyList())
            )
        )
        myFixture.configureFromExistingVirtualFile(mainVF)

        // Resolving 'i' populates the id map of 'B' while 'A' does not declare it yet.
        assertNull(myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolve())

        // Declare the field in 'A', which is outside of the subtree of 'B'.
        val document = myFixture.getDocument(myFixture.file)
        WriteCommandAction.runWriteCommandAction(project) {
            document.insertString(document.text.indexOf('{') + 1, "int i = 5;")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }

        val element = assertInstanceOf(
            myFixture.file.findReferenceAt(myFixture.caretOffset)?.resolve(), TableGenFieldBodyItem::class.java
        )
        assertEquals("A", element.parentOfType<TableGenClassStatement>()?.name)
    }

    // A macro that is never '#define'd resolves to nothing (soft reference).
    fun `test ifndef unresolved`() = assertNull(
        resolveAcrossFiles(
            "test.td" to """
                #ifndef <caret>FOO
                #endif
            """
        )
    )

    override fun getTestDataPath(): String? {
        return "src/test/testData/references"
    }

    private inline fun <reified T> doTest(vararg additionalFiles: String): T {
        val name = getTestName(false).trim()

        val mainVF = myFixture.copyFileToProject("${name}.td")
        val list = additionalFiles.map { myFixture.copyFileToProject(it).parent }.toList()
        installCompileCommands(
            project, mapOf(
                mainVF to IncludePaths(list)
            )
        )

        myFixture.configureFromExistingVirtualFile(mainVF)
        return assertInstanceOf(myFixture.elementAtCaret, T::class.java)
    }


    private inline fun <reified T> doTestInline(source: String): T =
        assertInstanceOf(resolveAcrossFiles("test.td" to source), T::class.java)

    fun `test class resolves within the root asked for`() {
        // A file pasted in by two roots sees a different 'A' in each of them: whichever the root pastes in before it.
        myFixture.createFile("a.td", "class A;")
        myFixture.createFile("b.td", "class A;")
        val shared = myFixture.createFile("shared.td", "def : A;")
        val rootA = myFixture.createFile("rootA.td", "include \"a.td\"\ninclude \"shared.td\"")
        val rootB = myFixture.createFile("rootB.td", "include \"b.td\"\ninclude \"shared.td\"")
        val paths = IncludePaths(listOf(shared.parent))
        val update = compileCommandsUpdater(project)
        update(mapOf(rootA to paths, rootB to paths))

        myFixture.configureFromExistingVirtualFile(shared)
        val reference = myFixture.file.findReferenceAt(myFixture.file.text.indexOf("A;")) as TableGenClassReference
        val service = project.service<TableGenIncludeGraphService>()
        fun resolvedIn(context: TableGenCompilationContext) =
            TableGenClassReference.findVisibleClasses(reference.element, context).map { it.containingFile.name }

        // The platform resolves in the context of the first root reaching the file.
        assertResolvesToFile("a.td", reference.resolve())
        // Asking for the other root yields its answer rather than what was cached for the first one, and vice versa.
        assertEquals(listOf("b.td"), resolvedIn(service.compilationContextOf(rootB)))
        assertEquals(listOf("a.td"), resolvedIn(service.compilationContextOf(rootA)))

        // Swapping the priority of the roots switches what the platform sees.
        update(mapOf(rootB to paths, rootA to paths))
        assertResolvesToFile("b.td", reference.resolve())
    }

    fun `test def in ifdef branch taken once define is added to include`() {
        val config = myFixture.createFile("config.td", "")
        val main = myFixture.createFile(
            "main.td", """
                include "config.td"
                #ifdef FEATURE
                def A;
                #endif
                defvar x = A;
            """.trimIndent()
        )
        installCompileCommands(project, mapOf(main to IncludePaths(listOf(main.parent))))

        fun resolve(): PsiElement? {
            myFixture.configureFromExistingVirtualFile(main)
            return myFixture.file.findReferenceAt(myFixture.file.text.lastIndexOf("A;"))?.resolve()
        }
        assertNull(resolve())

        WriteCommandAction.runWriteCommandAction(project) {
            val document = FileDocumentManager.getInstance().getDocument(config)!!
            document.setText("#define FEATURE")
            PsiDocumentManager.getInstance(project).commitDocument(document)
        }
        awaitIncludeGraph(project)
        // The syntax tree has to agree with the stubs the reference resolves through.
        assertEquals("def A;", resolve()?.text)
    }

    /**
     * Creates [files], given as pairs of name and content with the root of the compilation being last, and returns what
     * the reference at the caret resolves to.
     */
    private fun resolveAcrossFiles(vararg files: Pair<String, String>): PsiElement? =
        referenceAcrossFiles(*files)?.resolve()

    /**
     * Like [resolveAcrossFiles] for a reference resolving to any number of elements.
     */
    private fun resolveAllAcrossFiles(vararg files: Pair<String, String>): List<PsiElement> =
        referenceAcrossFiles(*files).resolveAll()

    private fun PsiReference?.resolveAll(): List<PsiElement> =
        (this as PsiPolyVariantReference).multiResolve(false).map { it.element!! }

    /**
     * Returns what [reference] resolves to, see [computeOnSmallStack].
     */
    private fun resolveAllOnSmallStack(reference: PsiReference?): List<PsiElement> =
        computeOnSmallStack { reference.resolveAll() }

    private fun referenceAcrossFiles(vararg files: Pair<String, String>): PsiReference? {
        val virtualFiles = files.map { (name, content) -> myFixture.createFile(name, content.trimIndent()) }
        val root = virtualFiles.last()
        installCompileCommands(project, mapOf(root to IncludePaths(listOf(root.parent))))

        myFixture.configureFromExistingVirtualFile(virtualFiles[files.indexOfFirst { "<caret>" in it.second }])
        return myFixture.file.findReferenceAt(myFixture.caretOffset)
    }

    private fun assertResolvesToFile(file: String, element: PsiElement?) {
        assertNotNull(element)
        assertEquals(file, element!!.containingFile.name)
    }
}
