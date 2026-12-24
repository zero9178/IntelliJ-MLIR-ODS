package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.generated.psi.TableGenDeftypeStatement
import com.github.zero9178.mlirods.language.types.TableGenType
import com.github.zero9178.mlirods.language.types.TableGenUnknownType
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.github.zero9178.mlirods.model.projectContextDependentSuspendingCachedValue
import com.intellij.psi.PsiElement
import com.intellij.util.concurrency.annotations.RequiresBlockingContext
import com.intellij.util.concurrency.annotations.RequiresReadLock
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Interface used to inject methods into [TableGenDeftypeStatement].
 */
interface TableGenDeftypeStatementEx : PsiElement {
    /**
     * Returns the type this alias stands for within [context]. An alias never names itself, as TableGen only defines
     * it once it has parsed its type.
     *
     * This is for code that is a coroutine, with [aliasedTypeBlocking] for everything else.
     */
    @RequiresReadLock
    suspend fun aliasedType(context: TableGenCompilationContext): TableGenType = cachedAliasedType(context).await()

    /**
     * [aliasedType] for callers that cannot suspend.
     */
    @RequiresReadLock
    @RequiresBlockingContext
    fun aliasedTypeBlocking(context: TableGenCompilationContext): TableGenType =
        cachedAliasedType(context).getBlocking()

    // Values are cached per class of the provider, making it necessary for both variants to share this call site.
    private fun cachedAliasedType(context: TableGenCompilationContext) =
        projectContextDependentSuspendingCachedValue(this as TableGenDeftypeStatement, context, "aliased type") {
            val type = it.typeNode ?: return@projectContextDependentSuspendingCachedValue TableGenUnknownType
            // The type may again name an alias, and so on, to any length. Launched, it is computed from the bottom of
            // the stack of some thread instead of on top of ours.
            coroutineScope { async { type.toType(context) }.await() }
        }
}
