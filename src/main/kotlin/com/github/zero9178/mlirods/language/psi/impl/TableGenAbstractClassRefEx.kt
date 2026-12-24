package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.generated.psi.TableGenClassStatement
import com.github.zero9178.mlirods.language.psi.TableGenClassReference
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.psi.PsiElement
import com.intellij.util.concurrency.annotations.RequiresReadLock

interface TableGenAbstractClassRefEx : PsiElement, TableGenAbstractRefEx {
    /**
     * Returns the class being referenced within [context] or null if resolution failed or the name does not denote a
     * class, as a type naming a type alias does. Of the statements of the class, its definition is preferred to its
     * declarations.
     */
    @RequiresReadLock
    suspend fun referencedClass(context: TableGenCompilationContext): TableGenClassStatement? =
        referencedClassBlocking(context)

    /**
     * Blocking variant of [referencedClass] for platform entry points. Suspending code must use [referencedClass]
     * instead.
     */
    @RequiresReadLock
    fun referencedClassBlocking(context: TableGenCompilationContext): TableGenClassStatement? =
        referencedDefinitionBlocking(context) as? TableGenClassStatement

    /**
     * Returns what is being referenced within [context], or null if resolution failed, see
     * [TableGenClassReference.findVisibleClasses]. Anything requiring a class uses [referencedClass] instead.
     */
    override fun referencedDefinitionBlocking(context: TableGenCompilationContext): PsiElement? =
        preferDefinition(TableGenClassReference.findVisibleClasses(this, context))

    /**
     * Returns the name of the class being referenced.
     */
    val className: String
}
