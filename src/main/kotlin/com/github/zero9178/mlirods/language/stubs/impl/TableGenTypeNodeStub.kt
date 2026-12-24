package com.github.zero9178.mlirods.language.stubs.impl

import com.github.zero9178.mlirods.language.generated.psi.*
import com.github.zero9178.mlirods.language.generated.psi.impl.*
import com.github.zero9178.mlirods.language.psi.impl.TableGenPsiImplUtil.Companion.getIntegerValue
import com.github.zero9178.mlirods.language.stubs.TableGenStubElementType
import com.github.zero9178.mlirods.language.stubs.TableGenStubElementTypes
import com.intellij.psi.PsiElement
import com.intellij.psi.stubs.*

/**
 * Super type of all stub [TableGenTypeNode] instances.
 */
sealed interface TableGenTypeNodeStub : StubElement<TableGenTypeNode>

/**
 * Base class for file element types for any Psi class that does not need to extend [TableGenTypeNodeStub].
 */
sealed class TableGenAbstractTypeNodeStubElementType<PsiT : PsiElement>(
    debugName: String,
    psiConstructor: (TableGenTypeNodeStub, TableGenStubElementType<TableGenTypeNodeStub, PsiT>) -> PsiT
) : TableGenSingletonStubElementType<TableGenTypeNodeStub, PsiT>(
    debugName, psiConstructor, ::TableGenTypeNodeStubImpl
)

class TableGenBitTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenBitTypeNode>(
        debugName, ::TableGenBitTypeNodeImpl
    )

class TableGenIntTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenIntTypeNode>(
        debugName, ::TableGenIntTypeNodeImpl
    )

class TableGenStringTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenStringTypeNode>(
        debugName, ::TableGenStringTypeNodeImpl
    )

class TableGenDagTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenDagTypeNode>(
        debugName, ::TableGenDagTypeNodeImpl
    )

class TableGenCodeTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenCodeTypeNode>(
        debugName, ::TableGenCodeTypeNodeImpl
    )

/**
 * Stub interface of [TableGenBitsTypeNode].
 */
interface TableGenBitsTypeNodeStub : TableGenTypeNodeStub {
    val bits: Long?
}

class TableGenBitsTypeNodeStubElementType(
    debugName: String
) : TableGenStubElementType<TableGenBitsTypeNodeStub, TableGenBitsTypeNode>(
    debugName, ::TableGenBitsTypeNodeImpl
) {
    override fun createStub(
        psi: TableGenBitsTypeNode, parentStub: StubElement<out PsiElement?>?
    ): TableGenBitsTypeNodeStub {
        return TableGenBitsTypeNodeStubImpl(psi.integer?.let { getIntegerValue(it) }, parentStub)
    }

    override fun serialize(stub: TableGenBitsTypeNodeStub, dataStream: StubOutputStream) {
        dataStream.writeLong(stub.bits ?: -1)
    }

    override fun deserialize(
        dataStream: StubInputStream, parentStub: StubElement<*>?
    ): TableGenBitsTypeNodeStub {
        val i = dataStream.readLong()
        return when (i) {
            -1L -> TableGenBitsTypeNodeStubImpl(null, parentStub)
            else -> TableGenBitsTypeNodeStubImpl(i, parentStub)
        }
    }
}

private class TableGenBitsTypeNodeStubImpl(
    override val bits: Long?, parent: StubElement<out PsiElement>?
) : StubBase<TableGenTypeNode>(
    parent, TableGenStubElementTypes.BITS_TYPE_NODE
), TableGenBitsTypeNodeStub

class TableGenListTypeNodeStubElementType(debugName: String) :
    TableGenAbstractTypeNodeStubElementType<TableGenListTypeNode>(
        debugName, ::TableGenListTypeNodeImpl
    )

/**
 * Stub interface of [TableGenTypeIdentifierNode].
 */
interface TableGenTypeIdentifierNodeStub : TableGenTypeNodeStub {
    val className: String
}

class TableGenTypeIdentifierNodeStubElementType(
    debugName: String
) : TableGenStubElementType<TableGenTypeIdentifierNodeStub, TableGenTypeIdentifierNode>(
    debugName, ::TableGenTypeIdentifierNodeImpl
) {
    override fun createStub(
        psi: TableGenTypeIdentifierNode, parentStub: StubElement<out PsiElement?>?
    ): TableGenTypeIdentifierNodeStub {
        return TableGenTypeIdentifierNodeStubImpl(psi.classIdentifier.text, parentStub)
    }

    override fun serialize(stub: TableGenTypeIdentifierNodeStub, dataStream: StubOutputStream) {
        dataStream.writeUTFFast(stub.className)
    }

    override fun deserialize(
        dataStream: StubInputStream, parentStub: StubElement<*>?
    ): TableGenTypeIdentifierNodeStub = TableGenTypeIdentifierNodeStubImpl(dataStream.readUTFFast(), parentStub)
}

private class TableGenTypeIdentifierNodeStubImpl(
    override val className: String, parent: StubElement<out PsiElement>?
) : StubBase<TableGenTypeNode>(
    parent, TableGenStubElementTypes.TYPE_IDENTIFIER_NODE
), TableGenTypeIdentifierNodeStub

/**
 * Stub node implementation for any class that does not need to extend [TableGenTypeNode].
 */
private class TableGenTypeNodeStubImpl(
    parent: StubElement<out PsiElement>?,
    elementType: IStubElementType<*, *>,
) : StubBase<TableGenTypeNode>(
    parent, elementType
), TableGenTypeNodeStub
