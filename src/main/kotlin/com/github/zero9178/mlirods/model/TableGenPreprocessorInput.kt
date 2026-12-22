package com.github.zero9178.mlirods.model

/**
 * What the preprocessor of a file needs to know about the text of the compilation surrounding it: which macros are
 * defined at its beginning, and which macros each of its 'include' directives defines.
 *
 * Both only ever name macros the file tests with an '#ifdef' or '#ifndef' directive, as no other macro makes a
 * difference to how the file is parsed. Two inputs being equal therefore means the file parses the same with either.
 */
data class TableGenPreprocessorInput(
    /**
     * Macros defined before the first token of the file.
     */
    val defines: Set<String> = emptySet(),
    /**
     * Macros defined once an 'include' directive has been processed, keyed by the index of the directive among the
     * 'include' directives the preprocessor processes, i.e. those outside of skipped blocks, in lexical order. A
     * directive missing from the map defines nothing the file tests.
     */
    val definesAfterInclude: Map<Int, Set<String>> = emptyMap(),
) {
    companion object {
        /**
         * Input of a file nothing is known about: nothing is defined outside the file.
         */
        val EMPTY = TableGenPreprocessorInput()
    }
}
