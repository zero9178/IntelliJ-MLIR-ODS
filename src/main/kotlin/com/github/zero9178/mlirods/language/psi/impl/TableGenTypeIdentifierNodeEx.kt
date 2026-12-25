package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.generated.psi.TableGenClassStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenDeftypeStatement
import com.github.zero9178.mlirods.language.psi.TableGenTypeIdentifierReference
import com.github.zero9178.mlirods.language.stubs.impl.TableGenTypeIdentifierNodeStub
import com.github.zero9178.mlirods.language.stubs.impl.TableGenTypeNodeStub
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.github.zero9178.mlirods.language.generated.psi.TableGenTypeIdentifierNode
import com.github.zero9178.mlirods.language.types.TableGenRecordType
import com.github.zero9178.mlirods.language.types.TableGenType
import com.intellij.psi.PsiElement
import com.intellij.psi.StubBasedPsiElement
import com.intellij.util.concurrency.annotations.RequiresBlockingContext
import com.intellij.util.concurrency.annotations.RequiresReadLock

interface TableGenTypeIdentifierNodeEx : StubBasedPsiElement<TableGenTypeNodeStub>, TableGenAbstractClassRefEx,
    TableGenTypeNodeEx {
    override fun getStub(): TableGenTypeIdentifierNodeStub?

    /**
     * Returns the class or type alias being referenced within [context], or null if resolution failed, see
     * [TableGenTypeIdentifierReference.findTargets].
     */
    override fun referencedDefinitionBlocking(context: TableGenCompilationContext): PsiElement? {
        val targets = TableGenTypeIdentifierReference.findTargets(this, context)
        return targets.singleOrNull() as? TableGenDeftypeStatement
            ?: preferDefinition(targets.filterIsInstance<TableGenClassStatement>())
    }

    /**
     * Returns the type an alias this refers to stands for, see [TableGenDeftypeStatementEx.aliasedType], and the record
     * type of the class it names otherwise.
     */
    @RequiresReadLock
    override suspend fun toType(context: TableGenCompilationContext): TableGenType =
        (referencedDefinition(context) as? TableGenDeftypeStatement)?.aliasedType(context)
            ?: TableGenRecordType.create(this as TableGenTypeIdentifierNode)

    @RequiresReadLock
    @RequiresBlockingContext
    override fun toTypeBlocking(context: TableGenCompilationContext): TableGenType =
        (referencedDefinitionBlocking(context) as? TableGenDeftypeStatement)?.aliasedTypeBlocking(context)
            ?: TableGenRecordType.create(this as TableGenTypeIdentifierNode)
}
