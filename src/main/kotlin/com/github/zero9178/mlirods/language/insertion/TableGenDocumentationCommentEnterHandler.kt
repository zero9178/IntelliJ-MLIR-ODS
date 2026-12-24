package com.github.zero9178.mlirods.language.insertion

import com.github.zero9178.mlirods.language.TableGenFileType
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.psi.TableGenComment
import com.intellij.codeInsight.editorActions.enter.EnterHandlerDelegate
import com.intellij.openapi.actionSystem.DataContext
import com.intellij.openapi.editor.Editor
import com.intellij.openapi.editor.actionSystem.EditorActionHandler
import com.intellij.openapi.util.Ref
import com.intellij.psi.PsiDocumentManager
import com.intellij.psi.PsiFile
import com.intellij.util.DocumentUtil

/**
 * Continues a line comment documenting an element when pressing enter at its end.
 *
 * The platform only continues a line comment if text following the caret has to be kept within it, as an ordinary
 * comment is usually finished at its end. Documentation on the other hand commonly spans multiple lines.
 */
internal class TableGenDocumentationCommentEnterHandler : EnterHandlerDelegate {
    override fun preprocessEnter(
        file: PsiFile,
        editor: Editor,
        caretOffset: Ref<Int>,
        caretAdvance: Ref<Int>,
        dataContext: DataContext,
        originalHandler: EditorActionHandler?
    ): EnterHandlerDelegate.Result {
        if (file.fileType != TableGenFileType.INSTANCE) return EnterHandlerDelegate.Result.Continue

        val offset = caretOffset.get()
        val document = editor.document
        val lineEnd = DocumentUtil.getLineEndOffset(offset, document)
        // Splitting a comment is handled by the platform.
        if (offset == 0 || document.charsSequence.subSequence(offset, lineEnd).isNotBlank())
            return EnterHandlerDelegate.Result.Continue

        // Avoid committing the document whenever enter is pressed outside a comment.
        if (editor.highlighter.createIterator(offset - 1).tokenType != TableGenTypes.LINE_COMMENT)
            return EnterHandlerDelegate.Result.Continue

        PsiDocumentManager.getInstance(file.project).commitDocument(document)
        val comment = file.findElementAt(offset - 1) as? TableGenComment
        if (comment?.docComment == null) return EnterHandlerDelegate.Result.Continue

        val text = comment.text
        val prefix = TableGenCommenter().lineCommentPrefixes.first(text::startsWith)
        // Like the platform, align the text of the new line with that of the current one.
        val spacing = text.drop(prefix.length).takeWhile { it == ' ' || it == '\t' }.ifEmpty { " " }
        document.replaceString(offset, lineEnd, prefix + spacing)
        caretAdvance.set(prefix.length + spacing.length)
        return EnterHandlerDelegate.Result.DefaultForceIndent
    }
}
