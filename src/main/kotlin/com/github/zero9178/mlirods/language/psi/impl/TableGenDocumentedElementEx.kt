package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.generated.psi.TableGenDocComment
import com.intellij.psi.PsiElement
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.startOffset

/**
 * An element that can be documented by the comments directly preceding it. These are part of the element, which
 * therefore starts at its documentation.
 */
interface TableGenDocumentedElementEx : PsiElement {
    /**
     * The documentation of the element or null if it has none.
     */
    val docComment: TableGenDocComment?

    /**
     * The offset at which the element starts when leaving out its documentation.
     */
    val startOffsetSkippingDocumentation: Int
        get() = (docComment?.let(PsiTreeUtil::skipWhitespacesAndCommentsForward) ?: this).startOffset
}
