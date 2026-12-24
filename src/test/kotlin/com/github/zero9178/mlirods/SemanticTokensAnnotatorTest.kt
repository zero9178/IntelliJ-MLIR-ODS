package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.IncludePaths
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class SemanticTokensAnnotatorTest : BasePlatformTestCase() {

    fun `test let identifier`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)
        
        myFixture.configureByText(
            "test.td", """
            let <text_attr textAttributesKey="TABLEGEN_KEYWORD">prepend</text_attr> <text_attr textAttributesKey="TABLEGEN_FIELD">s</text_attr> = 5 in {
                class Foo {
                    string <text_attr textAttributesKey="TABLEGEN_FIELD">s</text_attr> = ?;
                }
            }
            def Foo : Foo {
                let <text_attr textAttributesKey="TABLEGEN_KEYWORD">append</text_attr> <text_attr textAttributesKey="TABLEGEN_FIELD">s</text_attr> = "";
            }
            defvar test = Foo.<text_attr textAttributesKey="TABLEGEN_FIELD">s</text_attr>;
            #define <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FOO</text_attr>
            #ifdef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FOO</text_attr>
            #ifndef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FOO</text_attr>
            
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE"></text_attr>#endif
            #endif
            class Bar {
                int <text_attr textAttributesKey="TABLEGEN_FIELD">i</text_attr> = 0;
                defvar j = <text_attr textAttributesKey="TABLEGEN_FIELD">i</text_attr>;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }

    fun `test branch not taken is skipped code`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.configureByText(
            "test.td", """
            #ifdef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FEATURE</text_attr>
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE">def A;
            </text_attr>#else
            def B;
            #endif
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }

    fun `test comments of branch not taken are skipped code`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.configureByText(
            "test.td", """
            #ifdef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">N</text_attr> // directive
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE">// leading
            /* block */
            code
            // trailing
            </text_attr>#endif // directive
            #ifdef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">N</text_attr>
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE">// only a comment
            </text_attr>#endif
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }

    fun `test branch not taken through define in include is skipped code`() {
        myFixture.addFileToProject("config.td", "#define FEATURE")
        val main = myFixture.configureByText(
            "test.td", """
            include "config.td"
            #ifdef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FEATURE</text_attr>
            def A;
            #ifndef <text_attr textAttributesKey="TABLEGEN_PREPROCESSOR_MACRO_NAME">FEATURE</text_attr>
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE">def B;
            #ifdef FEATURE
            def C;
            #endif
            </text_attr>#endif
            #else
            <text_attr textAttributesKey="TABLEGEN_SKIPPED_CODE">def D;
            </text_attr>#endif
        """.trimIndent()
        )
        installCompileCommands(project, mapOf(main.virtualFile to IncludePaths(listOf(main.virtualFile.parent))))
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.checkHighlighting(false, true, false)
    }

    fun `test documentation comments`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.configureByText(
            "test.td", """
            // Detached.

            <text_attr textAttributesKey="TABLEGEN_DOC_COMMENT">/// Multiple lines
            /* and kinds. */</text_attr>
            class A { // Trailing.
                <text_attr textAttributesKey="TABLEGEN_DOC_COMMENT">// Field.</text_attr>
                int <text_attr textAttributesKey="TABLEGEN_FIELD">i</text_attr> = 0;
                // Not documentation.
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }

    fun `test broken let`() {
        myFixture.configureByText(
            "test.td", """
            let
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false, true)
    }

    fun `test named argument in class instantiation`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            defvar v = C<1, <text_attr textAttributesKey="TABLEGEN_NAMED_ARGUMENT">b =</text_attr> 2>;
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }

    fun `test named argument in class ref`() {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        myFixture.configureByText(
            "test.td", """
            class C<int a>;
            def D : C<<text_attr textAttributesKey="TABLEGEN_NAMED_ARGUMENT">a =</text_attr> 1>;
        """.trimIndent()
        )
        myFixture.checkHighlighting(false, true, false)
    }
}