package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.IncludePaths
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.impl.DaemonCodeAnalyzerImpl
import com.intellij.codeInsight.navigation.NavigationGutterIconRenderer
import com.intellij.testFramework.ExpectedHighlightingData
import com.intellij.testFramework.IndexingTestUtil
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class LineMarkerTest : BasePlatformTestCase() {
    fun `test let override`() = doTest(
        """
            class <lineMarker descr="Navigate to derived records of 'A'">A</lineMarker> {
                int <lineMarker descr="Navigate to overriding values of 'i'">i</lineMarker> = 5;
                let <lineMarker descr="Navigate to overriding values of 'i'">i</lineMarker> = 7;
            }
            def B : A {
                let <lineMarker descr="Navigate to previous value of 'i'">i</lineMarker> = 8;
            }
        """.trimIndent()
    )

    // Unlike a field, the enclosing 'let' overridden by the body is not where the field name navigates to.
    fun `test enclosing let override`() = doTest(
        """
            class <lineMarker descr="Navigate to derived records of 'A'">A</lineMarker> {
                int <lineMarker descr="Navigate to overriding values of 'i'">i</lineMarker> = 5;
            }
            let i = 7 in
            def B : A {
                let <lineMarker descr="Navigate to previous value of 'i'">i</lineMarker> = 8;
            }
        """.trimIndent()
    )

    fun `test derived class`() = doTest(
        """
            class <lineMarker descr="Navigate to derived records of 'A'">A</lineMarker> {}
            class B : A;
        """.trimIndent()
    )

    fun `test field redef`() = doTest(
        """
            class <lineMarker descr="Navigate to derived records of 'A'">A</lineMarker> {
                int <lineMarker descr="Navigate to overriding values of 'i'">i</lineMarker> = 5;
            }
            def B : A {
                int <lineMarker descr="Navigate to previous value of 'i'">i</lineMarker> = 7;
            }
        """.trimIndent()
    )

    fun `test class declaration`() = doTest(
        """
            class <lineMarker descr="Navigate to definition of class 'A'">A</lineMarker>;
            class <lineMarker descr="Navigate to definition of class 'A'">A</lineMarker>;
            class A {}
        """.trimIndent()
    )

    fun `test class declaration without definition`() = doTest(
        """
            class A;
            class B {}
        """.trimIndent()
    )

    // Declaring a class after it was defined is an error, and does not declare the definition.
    fun `test class declaration after definition`() = doTest(
        """
            class A<int i>;
            class A;
            class A<int j>;
        """.trimIndent()
    )

    fun `test class declaration navigates to first definition`() {
        myFixture.configureByText(
            "test.td", """
                class A<caret>;
                class A<int first>;
                class A<int second>;
            """.trimIndent()
        )

        assertEquals("class A<int first>;", navigateToDefinition())
    }

    fun `test class declaration defined in including file`() {
        val declaration = myFixture.addFileToProject("declaration.td", "class A<caret>;")
        val root = myFixture.addFileToProject(
            "root.td", """
                include "declaration.td"
                include "definition.td"
            """.trimIndent()
        )
        myFixture.addFileToProject("definition.td", "class A<int included>;")
        // Defines a class of the same name, but is not part of any compilation 'declaration.td' is part of.
        myFixture.addFileToProject("unrelated.td", "class A<int unrelated>;")
        installCompileCommands(
            project, mapOf(root.virtualFile to IncludePaths(listOf(root.virtualFile.parent)))
        )
        myFixture.configureFromExistingVirtualFile(declaration.virtualFile)

        assertEquals("class A<int included>;", navigateToDefinition())
    }

    /**
     * Clicks the only gutter icon at the caret and returns the text of the class statement it navigates to.
     */
    private fun navigateToDefinition(): String? {
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        val renderer = assertOneElement(myFixture.findGuttersAtCaret()) as LineMarkerInfo.LineMarkerGutterIconRenderer<*>
        val handler = renderer.lineMarkerInfo.navigationHandler as NavigationGutterIconRenderer
        return assertOneElement(handler.targetElements).text
    }

    private fun doTest(source: String) = run {
        val file = myFixture.configureByText("test.td", source)
        IndexingTestUtil.waitUntilIndexesAreReady(project)

        val document = myFixture.editor.document
        val data = ExpectedHighlightingData(document, false, false)
        data.init()

        myFixture.doHighlighting()
        val markerInfos = DaemonCodeAnalyzerImpl.getLineMarkers(document, project)
        data.checkLineMarkers(file, markerInfos, document.text)
    }
}