package com.github.zero9178.mlirods.language.psi

import com.github.zero9178.mlirods.index.CLASS_INDEX
import com.github.zero9178.mlirods.index.DEFTYPE_INDEX
import com.github.zero9178.mlirods.index.getVisibleElements
import com.github.zero9178.mlirods.language.completion.createLookupElement
import com.github.zero9178.mlirods.language.generated.psi.TableGenDeftypeStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenTypeIdentifierNode
import com.github.zero9178.mlirods.language.psi.impl.TableGenTypeIdentifierNodeEx
import com.github.zero9178.mlirods.language.stubs.disallowTreeLoading
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.github.zero9178.mlirods.model.getProjectContextDependentCache
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.openapi.project.DumbService
import com.intellij.openapi.project.IndexNotReadyException
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiElementResolveResult
import com.intellij.psi.PsiNamedElement
import com.intellij.psi.PsiReferenceBase
import com.intellij.psi.ResolveResult
import com.intellij.psi.util.parentOfType
import com.intellij.util.concurrency.annotations.RequiresReadLock

/**
 * Implements the lookup procedure for an identifier naming a type, which is either a class or a type alias introduced
 * by 'deftype'. Type aliases live in a namespace of their own, so nothing but a type names one. References that only
 * ever name a class are implemented by [TableGenClassReference].
 */
class TableGenTypeIdentifierReference(element: TableGenTypeIdentifierNode) :
    PsiReferenceBase.Poly<TableGenTypeIdentifierNode>(element) {

    override fun hashCode(): Int {
        return element.hashCode()
    }

    override fun equals(other: Any?): Boolean {
        return element === (other as? TableGenTypeIdentifierReference)?.element
    }

    companion object {
        /**
         * Returns the type alias [element] is part of the type of, which it never names: TableGen only defines an alias
         * once it has parsed its type.
         */
        private fun enclosingAlias(element: PsiElement) = element.parentOfType<TableGenDeftypeStatement>()

        /**
         * Returns the statements the type [element] refers to within [context]: either the 'deftype' statement of its
         * name closest to it, or all statements of the class of its name visible from it, in text order. This is what
         * resolving the reference and every lookup on the PSI itself are built on.
         *
         * A name may denote both an alias and a class, which TableGen reports as an error. Like everywhere else, the
         * latest of them is then assumed to be the one meant.
         */
        @RequiresReadLock
        fun findTargets(
            element: TableGenTypeIdentifierNodeEx, context: TableGenCompilationContext
        ): List<PsiNamedElement> = getProjectContextDependentCache(element, context) { element ->
            if (DumbService.isDumb(element.project)) throw IndexNotReadyException.create()

            disallowTreeLoading {
                val name = element.className
                val seenFrom = context.at(element)
                val classes = CLASS_INDEX.getVisibleElements(name, seenFrom).sortedWith(seenFrom.textOrder)
                val alias = DEFTYPE_INDEX.getVisibleElements(name, seenFrom)
                    .filter { it != enclosingAlias(element) }.maxWithOrNull(seenFrom.textOrder)
                val latest = listOfNotNull(classes.lastOrNull(), alias).maxWithOrNull(seenFrom.textOrder)
                if (latest is TableGenDeftypeStatement) listOf(latest) else classes
            }
        }

        /**
         * Returns all completion variants at the given [positionToken], which are the classes
         * [TableGenClassReference.getVariants] returns and the type aliases of the file.
         * [positionToken] should be an identifier token.
         */
        fun getVariants(positionToken: PsiElement): Sequence<LookupElement> {
            val enclosingAlias = enclosingAlias(positionToken)
            val aliases = statementsBefore(positionToken).filterIsInstance<TableGenDeftypeStatement>()
                .filter { it != enclosingAlias }
            return TableGenClassReference.getVariants(positionToken) +
                    aliases.map { createLookupElement(it, positionToken) }
        }
    }

    override fun getVariants() = getVariants(element.classIdentifier).toList().toTypedArray()

    /**
     * Resolves the reference in the context the platform sees the file in, i.e. the one it derives from the include
     * graph. Anything that already has a context in hand should use [findTargets] instead.
     */
    @RequiresReadLock
    override fun multiResolve(incompleteCode: Boolean): Array<out ResolveResult> =
        PsiElementResolveResult.createResults(findTargets(element, TableGenCompilationContext.activeFor(element)))
}
