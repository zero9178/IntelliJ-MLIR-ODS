package com.github.zero9178.mlirods.language.highlighting

import com.github.zero9178.mlirods.color.DOC_COMMENT
import com.github.zero9178.mlirods.color.FIELD
import com.github.zero9178.mlirods.color.KEYWORD
import com.github.zero9178.mlirods.color.NAMED_ARGUMENT
import com.github.zero9178.mlirods.color.PREPROCESSOR_MACRO_NAME
import com.github.zero9178.mlirods.color.SKIPPED_CODE
import com.github.zero9178.mlirods.language.psi.TableGenFile
import com.github.zero9178.mlirods.language.generated.psi.*
import com.github.zero9178.mlirods.language.psi.TableGenFieldIdentifierNode
import com.github.zero9178.mlirods.language.annotator.compilationContext
import com.github.zero9178.mlirods.language.psi.impl.TableGenAbstractLetItem
import com.intellij.codeInsight.daemon.impl.HighlightInfo
import com.intellij.codeInsight.daemon.impl.HighlightInfoType
import com.intellij.codeInsight.daemon.impl.HighlightVisitor
import com.intellij.codeInsight.daemon.impl.analysis.HighlightInfoHolder
import com.intellij.openapi.project.DumbAware
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile

internal class TableGenDumbAwareSemanticTokensAnnotator : HighlightVisitor, DumbAware {

    private var myHolder: HighlightInfoHolder? = null


    private fun addInfo(highlightInfo: HighlightInfo?) {
        // 'analyze' sets the holder before running the action that visits anything, so a visit outside of it means the
        // platform called this visitor in a way it was not written for.
        checkNotNull(myHolder) { "visited an element outside of 'analyze'" }.add(highlightInfo)
    }

    override fun clone(): HighlightVisitor {
        return TableGenDumbAwareSemanticTokensAnnotator()
    }

    override fun suitableForFile(file: PsiFile): Boolean {
        return file is TableGenFile
    }

    override fun analyze(
        file: PsiFile, updateWholeFile: Boolean, holder: HighlightInfoHolder, action: Runnable
    ): Boolean {
        myHolder = holder
        action.run()
        return true
    }

    override fun visit(element: PsiElement) {
        when (element) {
            is TableGenFieldIdentifierNode -> {
                element.fieldIdentifier?.let {
                    addInfo(
                        HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(it)
                            .textAttributes(FIELD).create()
                    )
                }
                if (element is TableGenAbstractLetItem) {
                    element.letModeIdentifier?.let {
                        if (element.letMode == null) return@let

                        addInfo(
                            HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(it)
                                .textAttributes(KEYWORD).create()
                        )
                    }
                }
            }

            is TableGenDocComment -> {
                // What makes a comment documentation is its position, which the lexer does not know about.
                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(element)
                        .textAttributes(DOC_COMMENT).create()
                )
            }

            is TableGenDefineDirective -> {
                val identifier = element.identifier ?: return
                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(identifier)
                        .textAttributes(PREPROCESSOR_MACRO_NAME).create()
                )
            }

            is TableGenIfdefIfndefDirective -> {
                val identifier = element.identifier ?: return
                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(identifier)
                        .textAttributes(PREPROCESSOR_MACRO_NAME).create()
                )
            }

            is TableGenSkippedCodeBlock -> {
                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(element)
                        .textAttributes(SKIPPED_CODE).create()
                )
            }

            is TableGenArgValueItem -> {
                val identifier = element.identifier ?: return
                val equalSign = element.equalsSign ?: return

                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(
                            element, identifier.textRangeInParent.union(equalSign.textRangeInParent)
                        ).textAttributes(NAMED_ARGUMENT).create()
                )
            }
        }
    }
}

internal class TableGenSemanticTokensAnnotator : HighlightVisitor {

    private var myHolder: HighlightInfoHolder? = null

    // 'analyze' sets the holder before running the action that visits anything, so a visit outside of it means the
    // platform called this visitor in a way it was not written for.
    private val holder: HighlightInfoHolder
        get() = checkNotNull(myHolder) { "visited an element outside of 'analyze'" }

    private fun addInfo(highlightInfo: HighlightInfo?) = holder.add(highlightInfo)

    override fun clone(): HighlightVisitor {
        return TableGenSemanticTokensAnnotator()
    }

    override fun suitableForFile(file: PsiFile): Boolean {
        return file is TableGenFile
    }

    override fun analyze(
        file: PsiFile, updateWholeFile: Boolean, holder: HighlightInfoHolder, action: Runnable
    ): Boolean {
        myHolder = holder
        action.run()
        return true
    }

    override fun visit(element: PsiElement) {
        when (element) {
            is TableGenIdentifierValueNode -> {
                // A highlight visitor is where the IDE enters: the context is decided once per file analyzed.
                val context = holder.annotationSession.compilationContext
                if (element.referencedDefinitionBlocking(context) !is TableGenFieldBodyItem) return

                addInfo(
                    HighlightInfo.newHighlightInfo(HighlightInfoType.TEXT_ATTRIBUTES).range(element)
                        .textAttributes(FIELD).create()
                )
            }
        }
    }
}