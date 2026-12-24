package com.github.zero9178.mlirods.language

import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.psi.TableGenBlockComment
import com.github.zero9178.mlirods.language.psi.TableGenLineComment
import com.intellij.lang.ASTFactory
import com.intellij.psi.impl.source.tree.LeafElement
import com.intellij.psi.tree.IElementType

/**
 * Creates the PSI elements of tokens that have a dedicated class. All others use the platform's default.
 */
internal class TableGenASTFactory : ASTFactory() {
    override fun createLeaf(type: IElementType, text: CharSequence): LeafElement? = when (type) {
        TableGenTypes.LINE_COMMENT -> TableGenLineComment(text)
        TableGenTypes.BLOCK_COMMENT -> TableGenBlockComment(text)
        else -> null
    }
}
