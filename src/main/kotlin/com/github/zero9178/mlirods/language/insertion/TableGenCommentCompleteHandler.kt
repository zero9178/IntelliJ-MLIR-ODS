package com.github.zero9178.mlirods.language.insertion

import com.github.zero9178.mlirods.language.psi.TableGenBlockComment
import com.intellij.codeInsight.editorActions.CommentCompleteHandler
import com.intellij.lang.CodeDocumentationAwareCommenter
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiComment

/**
 * Tells the platform whether a block comment is closed, and therefore whether pressing enter within it should close it.
 * The platform's own check assumes comments do not nest, and would close a comment containing another one twice.
 */
internal class TableGenCommentCompleteHandler : CommentCompleteHandler {
    override fun isApplicable(comment: PsiComment, commenter: CodeDocumentationAwareCommenter) =
        comment is TableGenBlockComment

    override fun isCommentComplete(comment: PsiComment, commenter: CodeDocumentationAwareCommenter, editor: Editor) =
        (comment as TableGenBlockComment).isClosed
}
