package com.github.zero9178.mlirods.index

import com.github.zero9178.mlirods.language.generated.psi.TableGenDeftypeStatement
import com.intellij.psi.stubs.IntStubIndexExtension
import com.intellij.psi.stubs.StringStubIndexExtension
import com.intellij.psi.stubs.StubIndexKey

/**
 * Index mapping a type-alias name, as introduced by a 'deftype' statement, to the corresponding psi element.
 * 'deftype' names live in a separate namespace from value identifiers, hence the dedicated index.
 */
val DEFTYPE_INDEX = StubIndexKey.createIndexKey<String, TableGenDeftypeStatement>("DEFTYPE_INDEX")

/**
 * Index listing every named 'deftype' statement under the key 0.
 */
val ALL_DEFTYPES_INDEX = StubIndexKey.createIndexKey<Int, TableGenDeftypeStatement>("ALL_DEFTYPES_INDEX")

internal class TableGenDeftypeIndex : StringStubIndexExtension<TableGenDeftypeStatement>() {

    override fun getKey(): StubIndexKey<String, TableGenDeftypeStatement> {
        return DEFTYPE_INDEX
    }
}

internal class TableGenAllDeftypesIndex : IntStubIndexExtension<TableGenDeftypeStatement>() {

    override fun getKey(): StubIndexKey<Int, TableGenDeftypeStatement> {
        return ALL_DEFTYPES_INDEX
    }
}
