package com.github.zero9178.mlirods.language.format

import com.github.zero9178.mlirods.language.TableGenLanguage
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.intellij.formatting.*
import com.intellij.lang.ASTNode
import com.intellij.openapi.editor.Document
import com.intellij.openapi.util.TextRange

/**
 * Formatting model which never changes the lines within a token other than a comment. By default, lines of multiline
 * tokens are moved along with their first line, which would change the contents of code blocks.
 */
private class TableGenFormattingModel(delegate: FormattingModelEx) : FormattingModelEx by delegate,
    FormattingModelWithShiftIndentInsideDocumentRange {
    override fun shiftIndentInsideDocumentRange(document: Document, node: ASTNode?, range: TextRange, indent: Int) =
        // The lines of a comment are moved along with its first one, which is what returning null does.
        range.takeUnless { node?.elementType == TableGenTypes.BLOCK_COMMENT }

    // There is no node if the white space is at the end of the file.
    override fun adjustWhiteSpaceInsideDocument(node: ASTNode?, whiteSpace: String) = whiteSpace
}

internal class TableGenFormattingModelBuilder : FormattingModelBuilder {
    override fun createModel(formattingContext: FormattingContext): FormattingModel {
        val file = formattingContext.containingFile
        val settings = formattingContext.codeStyleSettings
        val context = TableGenBlockContext(file.text, settings.getCommonSettings(TableGenLanguage.INSTANCE))
        val root = TableGenBlock(file.node, context, Indent.getNoneIndent())
        val model = FormattingModelProvider.createFormattingModelForPsiFile(file, root, settings)
        // The kind of model created for a file.
        return TableGenFormattingModel(model as FormattingModelEx)
    }
}
