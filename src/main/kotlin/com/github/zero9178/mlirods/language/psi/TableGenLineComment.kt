package com.github.zero9178.mlirods.language.psi

import com.github.zero9178.mlirods.language.generated.TableGenTypes

/**
 * A comment extending to the end of the line.
 */
class TableGenLineComment(text: CharSequence) : TableGenComment(TableGenTypes.LINE_COMMENT, text) {
    override fun computeContentLines() = listOf(text.trimStart('/').removePrefix(" "))
}
