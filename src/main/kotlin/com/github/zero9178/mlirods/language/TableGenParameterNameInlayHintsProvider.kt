package com.github.zero9178.mlirods.language

import com.github.zero9178.mlirods.language.generated.psi.TableGenAbstractClassStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenArgValueItem
import com.github.zero9178.mlirods.language.generated.psi.TableGenFieldAccessValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenIdentifierValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenTemplateArgDecl
import com.github.zero9178.mlirods.language.psi.TableGenBlockComment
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
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.psi.util.parentOfType
import com.intellij.psi.util.startOffset

/**
 * Decides whether the name of a template argument is worth showing in front of a positional argument assigning to it.
 * Hints that are not are left out, unless the user enabled the option with the id [optionId].
 */
private class ParameterNameHeuristic(
    val optionId: String,
    val isUseful: (argument: TableGenArgValueItem, decl: TableGenTemplateArgDecl) -> Boolean
)

/**
 * The heuristics deciding whether a hint is shown. All of them have to agree to showing it. The option of each has to
 * be registered with the provider in the plugin.xml.
 */
private val HEURISTICS = listOf(
    // A reference to a variable or field of the same name already conveys the meaning of the argument as well as a hint
    // would.
    ParameterNameHeuristic("same.name") { argument, decl ->
        val referencedName = when (val value = argument.valueNode) {
            is TableGenIdentifierValueNode -> value.identifierText
            is TableGenFieldAccessValueNode -> value.fieldName
            else -> null
        }
        referencedName != decl.name
    },
    // There are no arguments to tell apart if a class or multiclass has just one template argument, whose meaning
    // usually follows from the name of the class.
    ParameterNameHeuristic("single.template.argument") { _, decl ->
        decl.parentOfType<TableGenAbstractClassStatement>()?.templateArgDeclList?.size != 1
    },
    // A name of a single character, e.g. 'p', does not describe the meaning of the argument.
    ParameterNameHeuristic("single.character.name") { _, decl -> decl.name?.length != 1 },
    // The author already explained the argument, in a comment such as '/*isCommutable=*/'. Line comments do not count,
    // as they usually belong to the argument before them on the same line.
    ParameterNameHeuristic("argument.comment") { argument, _ ->
        PsiTreeUtil.skipWhitespacesBackward(argument) !is TableGenBlockComment
    },
)

/**
 * Shows the name of the template argument a positional argument of a class or multiclass reference assigns to, in front
 * of the argument and in the syntax of a named argument. It is left out for arguments assigning to no template argument
 * and, depending on the options enabled, where one of the [HEURISTICS] considers it of no use to the reader.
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

            val addHint = {
                val position = InlineInlayPosition(value.startOffset, relatedToPrevious = false)
                sink.addPresentation(position, hintFormat = HintFormat.default) {
                    val action = InlayActionData(
                        PsiPointerInlayActionPayload(decl.createSmartPointer()),
                        PsiPointerInlayActionNavigationHandler.HANDLER_ID
                    )
                    text("$name =", action)
                }
            }
            // Require the options of all heuristics objecting to the hint.
            HEURISTICS.filterNot { it.isUseful(element, decl) }.fold(addHint) { block, heuristic ->
                { sink.whenOptionEnabled(heuristic.optionId, block) }
            }()
        }
    }
}
