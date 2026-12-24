package com.github.zero9178.mlirods.language

import com.github.zero9178.mlirods.language.generated.psi.*
import com.github.zero9178.mlirods.language.psi.TableGenFile
import com.intellij.openapi.util.NlsSafe
import com.intellij.psi.ElementDescriptionLocation
import com.intellij.psi.ElementDescriptionProvider
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiNamedElement
import com.intellij.usageView.UsageViewLongNameLocation
import com.intellij.usageView.UsageViewNodeTextLocation
import com.intellij.usageView.UsageViewTypeLocation

internal class TableGenElementDescriptionProvider : ElementDescriptionProvider {
    override fun getElementDescription(
        element: PsiElement, location: ElementDescriptionLocation
    ): @NlsSafe String? {
        if (element is PsiNamedElement) if (location is UsageViewLongNameLocation || location is UsageViewNodeTextLocation) getElementDescription(
            element,
            UsageViewTypeLocation.INSTANCE
        )?.let {
            element.name?.let { name ->
                return "$it '$name'"
            }
        }


        if (location !is UsageViewTypeLocation) return null

        return when (element) {
            is TableGenFieldBodyItem -> "field"
            is TableGenDefStatement -> "record"
            is TableGenDefvarStatement -> "variable"
            is TableGenDeftypeStatement -> "type alias"
            is TableGenClassStatement -> "class"
            is TableGenMulticlassStatement -> "multiclass"
            is TableGenDefineDirective -> "macro"
            is TableGenBangOperatorDefinition -> {
                when (val parent = element.parent) {
                    is TableGenForeachOperatorValueNode -> "iterator"
                    is TableGenFoldlOperatorValueNode -> {
                        when (element) {
                            parent.iterator -> "iterator"
                            parent.accmulator -> "accumulator"
                            else -> null
                        }
                    }
                    else -> null
                }
            }

            is TableGenFile -> "file"
            else -> null
        } ?: if (element.language == TableGenLanguage.INSTANCE)
        // Break infinite recursion between 'FindUsageProvider' and 'ElementDescriptionProvider'.
            ""
        else null
    }
}