package com.github.zero9178.mlirods.language.psi.impl

import com.github.zero9178.mlirods.language.LINE_STRING_LITERALS
import com.github.zero9178.mlirods.language.generated.psi.TableGenLineStringValue
import com.github.zero9178.mlirods.language.generated.psi.impl.TableGenStringValueNodeImpl
import com.github.zero9178.mlirods.language.stubs.impl.TableGenValueNodeStub
import com.github.zero9178.mlirods.language.values.TableGenStringValue
import com.intellij.lang.ASTNode
import com.intellij.psi.stubs.IStubElementType

abstract class TableGenLineStringValueMixin : TableGenStringValueNodeImpl, TableGenLineStringValue {

    constructor(node: ASTNode) : super(node)

    constructor(stub: TableGenValueNodeStub, stubType: IStubElementType<*, *>) : super(stub, stubType)

    // Only the literals are part of the value, not the whitespace, comments and directives between them.
    override fun evaluateAtomic() = TableGenStringValue(
        stub?.value ?: node.getChildren(LINE_STRING_LITERALS).joinToString("") { unescapeLineString(it.text) })
}
