package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.cache.SuspendingCachedValue
import com.github.zero9178.mlirods.language.types.TableGenType
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.psi.PsiElement
import com.intellij.util.concurrency.annotations.RequiresBlockingContext
import com.intellij.util.concurrency.annotations.RequiresReadLock

interface TableGenTypeNodeEx : PsiElement {
    /**
     * Returns the value representation of the type AST within [context], which determines what the names within it refer to.
     *
     * This is for code that is a coroutine, with [toTypeBlocking] for everything else. Only types whose computation
     * suspends override this, all others implement [toTypeBlocking].
     */
    @RequiresReadLock
    suspend fun toType(context: TableGenCompilationContext): TableGenType = toTypeBlocking(context)

    /**
     * [toType] for callers that cannot suspend. See [SuspendingCachedValue.getBlocking] for what is required of the
     * read action this is called in.
     */
    @RequiresReadLock
    @RequiresBlockingContext
    fun toTypeBlocking(context: TableGenCompilationContext): TableGenType
}
