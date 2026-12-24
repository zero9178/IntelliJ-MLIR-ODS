package com.github.zero9178.mlirods.language.psi

import com.github.zero9178.mlirods.language.generated.psi.TableGenDocComment
import com.intellij.psi.impl.source.tree.PsiCommentImpl
import com.intellij.psi.tree.IElementType

/**
 * Base class of all comments.
 */
sealed class TableGenComment(type: IElementType, text: CharSequence) : PsiCommentImpl(type, text) {
    /**
     * The lines of text within the comment with the comment syntax stripped.
     */
    val contentLines: List<String>
        get() = myContentLines ?: computeContentLines().also { myContentLines = it }

    // Never has to be invalidated, as the text of a leaf is immutable: changing the comment creates a new element.
    // Few of the many comments ever have their content requested, making an instance of 'Lazy' for each too costly.
    @Volatile
    private var myContentLines: List<String>? = null

    /**
     * The documentation this comment is part of or null if it does not document anything.
     */
    val docComment: TableGenDocComment?
        get() = parent as? TableGenDocComment

    protected abstract fun computeContentLines(): List<String>
}
