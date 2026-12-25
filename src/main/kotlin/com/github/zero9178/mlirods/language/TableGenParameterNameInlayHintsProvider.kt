package com.github.zero9178.mlirods.language

import com.github.zero9178.mlirods.language.generated.psi.TableGenArgValueItem
import com.github.zero9178.mlirods.language.generated.psi.TableGenFieldAccessValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenIdentifierValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenValueNode
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.codeInsight.hints.declarative.HintFormat
import com.intellij.codeInsight.hints.declarative.InlayActionData
import com.intellij.codeInsight.hints.declarative.InlayHintsCollector
import com.intellij.codeInsight.hints.declarative.InlayHintsProvider
import com.intellij.codeInsight.hints.declarative.InlayTreeSink
import com.intellij.codeInsight.hints.declarative.InlineInlayPosition
import com.intellij.codeInsight.hints.declarative.PsiPointerInlayActionNavigationHandler
import com.intellij.codeInsight.hints.declarative.PsiPointerInlayActionPayload
import com.intellij.codeInsight.hints.declarative.SharedBypassCollector
import com.intellij.openapi.editor.Editor
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiFile
import com.intellij.psi.createSmartPointer
import com.intellij.psi.util.startOffset

/**
 * Shows the name of the template argument a positional argument of a class or multiclass reference assigns to, in front
 * of the argument and in the syntax of a named argument. Like the parameter name hints of other languages, it is left
 * out where the name is already written, i.e. for named arguments and arguments that are references of the same name,
 * as well as for arguments assigning to no template argument.
 */
class TableGenParameterNameInlayHintsProvider : InlayHintsProvider {
    override fun createCollector(file: PsiFile, editor: Editor): InlayHintsCollector =
        Collector(TableGenCompilationContext.activeFor(file))

    private class Collector(private val context: TableGenCompilationContext) : SharedBypassCollector {
        override fun collectFromElement(element: PsiElement, sink: InlayTreeSink) {
            if (element !is TableGenArgValueItem || !element.isPositionalArgument) return
            val value = element.valueNode ?: return

            val decl = element.referencedDefinitionBlocking(context) ?: return
            val name = decl.name ?: return
            if (referencedName(value) == name) return

            val position = InlineInlayPosition(value.startOffset, relatedToPrevious = false)
            sink.addPresentation(position, hintFormat = HintFormat.default) {
                val action = InlayActionData(
                    PsiPointerInlayActionPayload(decl.createSmartPointer()),
                    PsiPointerInlayActionNavigationHandler.HANDLER_ID
                )
                text("$name =", action)
            }
        }

        /**
         * Returns the name [value] refers to if it is a reference to a variable or a field, which already conveys the
         * meaning of an argument as well as a hint would.
         */
        private fun referencedName(value: TableGenValueNode): String? = when (value) {
            is TableGenIdentifierValueNode -> value.identifierText
            is TableGenFieldAccessValueNode -> value.fieldName
            else -> null
        }
    }
}
