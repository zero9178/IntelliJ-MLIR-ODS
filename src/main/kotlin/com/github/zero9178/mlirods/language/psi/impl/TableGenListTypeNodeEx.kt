package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.generated.psi.TableGenListTypeNode
import com.github.zero9178.mlirods.language.types.TableGenListType
import com.github.zero9178.mlirods.language.types.TableGenType
import com.github.zero9178.mlirods.language.types.TableGenUnknownType
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.util.concurrency.annotations.RequiresBlockingContext
import com.intellij.util.concurrency.annotations.RequiresReadLock

/**
 * Interface used to inject methods into [TableGenListTypeNode].
 */
interface TableGenListTypeNodeEx : TableGenTypeNodeEx {
    @RequiresReadLock
    override suspend fun toType(context: TableGenCompilationContext): TableGenType =
        (this as TableGenListTypeNode).typeNode?.let { TableGenListType(it.toType(context)) } ?: TableGenUnknownType

    @RequiresReadLock
    @RequiresBlockingContext
    override fun toTypeBlocking(context: TableGenCompilationContext): TableGenType =
        (this as TableGenListTypeNode).typeNode?.let { TableGenListType(it.toTypeBlocking(context)) }
            ?: TableGenUnknownType
}
