package com.github.zero9178.mlirods.language.insertion

import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.intellij.lang.CodeDocumentationAwareCommenter
import com.intellij.psi.PsiComment

/**
 * Describes the comments of TableGen.
 *
 * Being a [CodeDocumentationAwareCommenter] is what makes the platform continue a comment when pressing enter within
 * it: the rest of a line comment moves to a new line comment, and the lines of a block comment whose lines start with
 * a '*' keep doing so.
 */
internal class TableGenCommenter : CodeDocumentationAwareCommenter {
    override fun getLineCommentPrefix() = "//"

    // The platform picks the first prefix found in a comment, so the longer one has to come first.
    override fun getLineCommentPrefixes() = listOf("///", "//")

    override fun getBlockCommentPrefix() = "/*"

    override fun getBlockCommentSuffix() = "*/"

    override fun getCommentedBlockCommentPrefix() = null

    override fun getCommentedBlockCommentSuffix() = null

    override fun getLineCommentTokenType() = TableGenTypes.LINE_COMMENT

    override fun getBlockCommentTokenType() = TableGenTypes.BLOCK_COMMENT

    // TableGen has no syntax of its own for documentation comments. The line prefix nevertheless has to be given, as
    // the platform also continues the lines of ordinary block comments with it.
    override fun getDocumentationCommentTokenType() = null

    override fun getDocumentationCommentPrefix() = null

    override fun getDocumentationCommentLinePrefix() = "*"

    override fun getDocumentationCommentSuffix() = null

    override fun isDocumentationComment(element: PsiComment) = false
}
