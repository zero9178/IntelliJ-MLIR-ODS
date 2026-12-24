package com.github.zero9178.mlirods

import com.intellij.testFramework.fixtures.BasePlatformTestCase

class FoldingTest : BasePlatformTestCase() {
    fun `test folding`() {
        myFixture.testFolding("$testDataPath/folding.td")
    }

    fun `test custom folding regions around documented elements`() {
        // The platform only supports one kind of marker per file.
        myFixture.testFolding("$testDataPath/regions.td")
        myFixture.testFolding("$testDataPath/editorFolds.td")
    }

    override fun getTestDataPath(): String? {
        return "src/test/testData/folding"
    }
}