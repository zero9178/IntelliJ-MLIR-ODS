package com.github.zero9178.mlirods.language.stubs.impl

import com.github.zero9178.mlirods.index.ALL_DEFTYPES_INDEX
import com.github.zero9178.mlirods.index.DEFTYPE_INDEX
import com.github.zero9178.mlirods.language.generated.psi.TableGenDeftypeStatement
import com.github.zero9178.mlirods.language.generated.psi.impl.TableGenDeftypeStatementImpl
import com.github.zero9178.mlirods.language.stubs.TableGenStubElementType
import com.github.zero9178.mlirods.language.stubs.TableGenStubElementTypes
import com.intellij.psi.PsiElement
import com.intellij.psi.stubs.*

/**
 * Stub interface for [TableGenDeftypeStatement].
 */
interface TableGenDeftypeStatementStub : StubElement<TableGenDeftypeStatement> {
    val name: String?
}

class TableGenDeftypeStatementStubElementType(debugName: String) :
    TableGenStubElementType<TableGenDeftypeStatementStub, TableGenDeftypeStatement>(
        debugName,
        ::TableGenDeftypeStatementImpl
    ) {

    override fun createStub(
        psi: TableGenDeftypeStatement, parentStub: StubElement<out PsiElement?>?
    ): TableGenDeftypeStatementStub {
        return TableGenDeftypeStatementStubImpl(psi.name, parentStub)
    }

    override fun serialize(
        stub: TableGenDeftypeStatementStub, dataStream: StubOutputStream
    ) {
        dataStream.writeName(stub.name)
    }

    override fun deserialize(
        dataStream: StubInputStream, parentStub: StubElement<*>?
    ): TableGenDeftypeStatementStub {
        return TableGenDeftypeStatementStubImpl(dataStream.readNameString(), parentStub)
    }

    override fun indexStub(stub: TableGenDeftypeStatementStub, sink: IndexSink) {
        // Type-alias names live in their own namespace, hence the dedicated index. An alias is global wherever it is
        // defined, be it within a 'let', 'foreach' or 'if'.
        stub.name?.let {
            sink.occurrence(DEFTYPE_INDEX, it)
            sink.occurrence(ALL_DEFTYPES_INDEX, 0)
        }
    }
}

private class TableGenDeftypeStatementStubImpl(
    override val name: String?,
    parent: StubElement<out PsiElement>?
) : StubBase<TableGenDeftypeStatement>(
    parent, TableGenStubElementTypes.DEFTYPE_STATEMENT
), TableGenDeftypeStatementStub
