package com.github.zero9178.mlirods.index

import com.github.zero9178.mlirods.index.TableGenPreprocessorDirective.*
import com.github.zero9178.mlirods.language.COMMENTS
import com.github.zero9178.mlirods.language.TableGenFileType
import com.github.zero9178.mlirods.language.TableGenLexerAdapter
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.isTableGenFile
import com.github.zero9178.mlirods.language.psi.impl.TableGenPsiImplUtil.Companion.getStringValue
import com.intellij.lexer.FilterLexer
import com.intellij.openapi.fileEditor.FileDocumentManager
import com.intellij.openapi.fileEditor.impl.LoadTextUtil
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.ThrowableComputable
import com.intellij.openapi.vfs.VirtualFile
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet
import com.intellij.util.concurrency.annotations.RequiresReadLock
import com.intellij.util.indexing.*
import com.intellij.util.io.DataExternalizer
import com.intellij.util.io.DataInputOutputUtil
import com.intellij.util.io.IOUtil
import java.io.DataInput
import java.io.DataOutput
import java.io.IOException

/**
 * A single preprocessor directive of a file as recorded by [PREPROCESSOR_INDEX].
 *
 * Directives deliberately do not record where in the file they are: an edit merely moving them leaves the directives
 * of a file and everything derived from them unchanged. A directive is identified by its position among the directives
 * of its file instead.
 */
sealed interface TableGenPreprocessorDirective {
    /**
     * A '#define' directive defining the macro [name].
     */
    data class Define(val name: String) : TableGenPreprocessorDirective

    /**
     * An '#ifdef' directive testing whether the macro [name] is defined.
     */
    data class Ifdef(val name: String) : TableGenPreprocessorDirective

    /**
     * An '#ifndef' directive testing whether the macro [name] is not defined.
     */
    data class Ifndef(val name: String) : TableGenPreprocessorDirective

    /**
     * An '#else' directive.
     */
    data object Else : TableGenPreprocessorDirective

    /**
     * An '#endif' directive.
     */
    data object Endif : TableGenPreprocessorDirective

    /**
     * An 'include' directive.
     */
    data class Include(
        /**
         * Value of the string literal of the directive, i.e. the path that is looked up in the include paths.
         */
        val suffix: String,
    ) : TableGenPreprocessorDirective
}

/**
 * Index mapping a file to all its preprocessor directives, including its 'include' directives, in lexical order.
 *
 * The point of this index is to make the include graph independent of a file's psi: reading the directives through the
 * psi requires the file's entire stub tree to be deserialized – or worse, the file to be parsed – which dwarfs the cost
 * of the graph update itself.
 *
 * The index is a pure function of the text of the file: which branches of the conditional directives are taken, and
 * therefore which 'include' directives are active, depends on the macros defined by the files included before and is
 * decided by whoever knows those.
 */
val PREPROCESSOR_INDEX = ID.create<Int, List<TableGenPreprocessorDirective>>("TableGenPreprocessorIndex")

internal class TableGenPreprocessorIndex : SingleEntryFileBasedIndexExtension<List<TableGenPreprocessorDirective>>() {

    override fun getName() = PREPROCESSOR_INDEX

    override fun getVersion() = 1

    override fun getInputFilter() = DefaultFileTypeSpecificInputFilter(TableGenFileType.INSTANCE)

    override fun getValueExternalizer(): DataExternalizer<List<TableGenPreprocessorDirective>> = Externalizer

    override fun getIndexer() = object : SingleEntryIndexer<List<TableGenPreprocessorDirective>>(false) {
        override fun computeValue(inputData: FileContent) = computePreprocessorDirectives(inputData.contentAsText)
    }

    private object Externalizer : DataExternalizer<List<TableGenPreprocessorDirective>> {
        private const val DEFINE = 0
        private const val IFDEF = 1
        private const val IFNDEF = 2
        private const val ELSE = 3
        private const val ENDIF = 4
        private const val INCLUDE = 5

        override fun save(out: DataOutput, value: List<TableGenPreprocessorDirective>) {
            DataInputOutputUtil.writeSeq(out, value) {
                when (it) {
                    is Define -> {
                        DataInputOutputUtil.writeINT(out, DEFINE)
                        IOUtil.writeUTF(out, it.name)
                    }

                    is Ifdef -> {
                        DataInputOutputUtil.writeINT(out, IFDEF)
                        IOUtil.writeUTF(out, it.name)
                    }

                    is Ifndef -> {
                        DataInputOutputUtil.writeINT(out, IFNDEF)
                        IOUtil.writeUTF(out, it.name)
                    }

                    is Else -> DataInputOutputUtil.writeINT(out, ELSE)
                    is Endif -> DataInputOutputUtil.writeINT(out, ENDIF)
                    is Include -> {
                        DataInputOutputUtil.writeINT(out, INCLUDE)
                        IOUtil.writeUTF(out, it.suffix)
                    }
                }
            }
        }

        override fun read(input: DataInput): List<TableGenPreprocessorDirective> {
            return DataInputOutputUtil.readSeq(input) {
                when (val tag = DataInputOutputUtil.readINT(input)) {
                    DEFINE -> Define(IOUtil.readUTF(input))
                    IFDEF -> Ifdef(IOUtil.readUTF(input))
                    IFNDEF -> Ifndef(IOUtil.readUTF(input))
                    ELSE -> Else
                    ENDIF -> Endif
                    INCLUDE -> Include(IOUtil.readUTF(input))
                    else -> throw IOException("Unknown preprocessor directive tag $tag")
                }
            }
        }
    }
}

/**
 * Returns all preprocessor directives contained in [text] in lexical order, mimicking how
 * [com.github.zero9178.mlirods.language.TableGenPreprocessingPsiBuilder] recognizes them.
 *
 * This deliberately only runs the lexer rather than the parser, making it roughly as expensive as reading the file.
 */
private fun computePreprocessorDirectives(text: CharSequence): List<TableGenPreprocessorDirective> {
    // Mimic the parser, which never sees whitespace or comments.
    val lexer =
        FilterLexer(TableGenLexerAdapter(), FilterLexer.SetFilter(TokenSet.orSet(COMMENTS, TokenSet.WHITE_SPACE)))
    lexer.start(text)

    /**
     * Returns the text of the operand of the directive just consumed if it is of type [type], consuming it, or `null`
     * otherwise. In the latter case, the directive is malformed and the current token is left alone, as it may start
     * a directive itself.
     */
    fun operand(type: IElementType): String? {
        if (lexer.tokenType != type) return null
        return lexer.tokenText.also { lexer.advance() }
    }

    val result = mutableListOf<TableGenPreprocessorDirective>()
    while (lexer.tokenType != null) {
        val type = lexer.tokenType
        lexer.advance()
        result += when (type) {
            TableGenTypes.HASHTAG_DEFINE -> operand(TableGenTypes.IDENTIFIER)?.let(::Define)
            TableGenTypes.HASHTAG_IFDEF -> operand(TableGenTypes.IDENTIFIER)?.let(::Ifdef)
            TableGenTypes.HASHTAG_IFNDEF -> operand(TableGenTypes.IDENTIFIER)?.let(::Ifndef)
            TableGenTypes.HASHTAG_ELSE -> Else
            TableGenTypes.HASHTAG_ENDIF -> Endif
            TableGenTypes.INCLUDE -> operand(TableGenTypes.LINE_STRING_LITERAL)?.let { Include(getStringValue(it)) }

            else -> null
        } ?: continue
    }
    return result
}

/**
 * Returns all preprocessor directives of [file] in lexical order.
 */
@RequiresReadLock
fun getPreprocessorDirectives(project: Project, file: VirtualFile): List<TableGenPreprocessorDirective> {
    // Only a TableGen file has preprocessor directives, and only a TableGen file is part of the index below. Anything
    // else has no text to lex in the first place: loading the text of a directory or of a binary file throws outright.
    if (!file.isTableGenFile) return emptyList()

    // A file that is being edited is only reflected in the index once it has been saved, making its directives have to
    // be computed from the document instead. This only ever applies to the handful of files that are open and is still
    // cheaper than going through the file's psi.
    val documentManager = FileDocumentManager.getInstance()
    documentManager.getCachedDocument(file)?.let {
        if (documentManager.isDocumentUnsaved(it)) return computePreprocessorDirectives(it.immutableCharSequence)
    }

    // Query the index even during dumb mode rather than waiting for indexing to finish: the include graph is what
    // contributes the content roots that indexing works off, so waiting on indexing is prone to deadlock. Only files
    // that are queued for re-indexing are withheld from us, every other file still answers from the index.
    DumbModeAccessType.RELIABLE_DATA_ONLY.ignoreDumbMode(ThrowableComputable {
        FileBasedIndex.getInstance().getSingleEntryIndexData(PREPROCESSOR_INDEX, file, project)
    })?.let { return it }

    // Either [file] is queued for re-indexing or it is not part of the index at all, the latter being the case for
    // files outside of the project's content roots. Lexing the file directly remains cheaper than going through its
    // psi, which would have to be parsed from scratch as no stubs exist for it either.
    return computePreprocessorDirectives(LoadTextUtil.loadText(file))
}
