package com.github.zero9178.mlirods.language.psi

import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.intellij.openapi.util.TextRange

/**
 * A block comment.
 *
 * Unlike in C++, block comments nest in TableGen: every comment opened within one has to be closed before the outer one
 * can be. A comment that is never closed extends to the end of the file.
 */
class TableGenBlockComment(text: CharSequence) : TableGenComment(TableGenTypes.BLOCK_COMMENT, text) {
    /**
     * Whether the comment is closed.
     */
    // Never has to be invalidated, as the text of a leaf is immutable: changing the comment creates a new element.
    val isClosed: Boolean by lazy(LazyThreadSafetyMode.PUBLICATION) { computeIsClosed() }

    /**
     * The range of the opening delimiter within the file.
     */
    val openingDelimiterRange: TextRange
        get() = TextRange.from(startOffset, 2)

    override fun computeContentLines() = text.removePrefix("/*").removeSuffix("*/").lines().map {
        it.trim().trimStart('*').removePrefix(" ")
    }

    private fun computeIsClosed(): Boolean {
        val text = chars
        var depth = 0
        var offset = 0
        while (offset + 1 < text.length) {
            if (text.startsWith("/*", offset)) {
                depth++
                offset += 2
            } else if (text.startsWith("*/", offset)) {
                if (--depth == 0) return true
                offset += 2
            } else {
                offset++
            }
        }
        return false
    }
}
