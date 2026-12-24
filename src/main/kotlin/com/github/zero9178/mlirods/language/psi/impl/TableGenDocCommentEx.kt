package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.psi.TableGenComment
import com.intellij.psi.PsiElement
import com.intellij.psi.util.childrenOfType

/**
 * The documentation of an element, made up of one or more comments.
 */
interface TableGenDocCommentEx : PsiElement {
    /**
     * The comments making up the documentation in source order.
     */
    val comments: List<TableGenComment>
        get() = childrenOfType()

    /**
     * The text of the documentation with the comment syntax stripped or null if it is blank.
     */
    val content: String?
        get() = comments.flatMap { it.contentLines }.takeUnless { lines -> lines.all { it.isBlank() } }
            ?.joinToString("\n")
}
