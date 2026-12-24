package com.github.zero9178.mlirods.language.linemarkers

import com.github.zero9178.mlirods.MyIcons
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.generated.psi.TableGenClassStatement
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.codeInsight.daemon.GutterName
import com.intellij.codeInsight.daemon.LineMarkerInfo
import com.intellij.codeInsight.daemon.LineMarkerProviderDescriptor
import com.intellij.codeInsight.navigation.NavigationGutterIconBuilder
import com.intellij.openapi.editor.markup.GutterIconRenderer
import com.intellij.psi.PsiElement
import com.intellij.psi.util.elementType
import javax.swing.Icon

/**
 * Adds line markers to class declarations that allow navigation to the definition of the class.
 */
internal class TableGenClassDefinitionLineMarkerProvider : LineMarkerProviderDescriptor() {
    override fun getName(): @GutterName String {
        return "Class definition"
    }

    override fun getIcon(): Icon {
        return MyIcons.TableGenClassDefinition
    }

    override fun getLineMarkerInfo(element: PsiElement): LineMarkerInfo<*>? {
        if (element.elementType != TableGenTypes.IDENTIFIER) return null

        val parent = element.parent as? TableGenClassStatement ?: return null

        // A line marker provider is where the IDE enters: the lookup happens in the context the file derives from the
        // include graph.
        val definition = parent.definitionOfDeclaration(TableGenCompilationContext.activeFor(element)) ?: return null

        return NavigationGutterIconBuilder.create(icon)
            .setTooltipText("Navigate to definition of class '${parent.name}'")
            .setAlignment(GutterIconRenderer.Alignment.RIGHT).setTarget(definition).createLineMarkerInfo(element)
    }
}
