package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.TableGenASTFactory
import com.github.zero9178.mlirods.language.TableGenLanguage
import com.github.zero9178.mlirods.language.TableGenParserDefinition
import com.intellij.lang.LanguageASTFactory
import com.intellij.lang.customFolding.VisualStudioCustomFoldingProvider
import com.intellij.lang.folding.CustomFoldingProvider
import com.intellij.testFramework.ParsingTestCase

class ParsingTest : ParsingTestCase("", "td", TableGenParserDefinition()) {
    override fun setUp() {
        super.setUp()
        registerExtensionPoint(CustomFoldingProvider.EP_NAME, CustomFoldingProvider::class.java)
        registerExtension(CustomFoldingProvider.EP_NAME, VisualStudioCustomFoldingProvider())
        LanguageASTFactory.INSTANCE.clearCache(TableGenLanguage.INSTANCE)
        addExplicitExtension(LanguageASTFactory.INSTANCE, TableGenLanguage.INSTANCE, TableGenASTFactory())
    }

    override fun tearDown() {
        try {
            // The factory is cached within the language, which outlives this test and the application it mocks.
            LanguageASTFactory.INSTANCE.clearCache(TableGenLanguage.INSTANCE)
        } catch (e: Throwable) {
            addSuppressedException(e)
        } finally {
            super.tearDown()
        }
    }

    fun testPreprocessor() = doTest(true, false)

    fun testStatements() = doTest(true, true)
    fun testExpressions() = doTest(true, true)
    fun testDocComments() = doTest(true, true)
    fun testErrorRecovery() = doTest(true, false)

    override fun getTestDataPath(): String? {
        return "src/test/testData/parser"
    }

    override fun includeRanges(): Boolean {
        return true
    }
}