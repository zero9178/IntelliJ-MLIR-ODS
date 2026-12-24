package com.github.zero9178.mlirods.language.generated

import com.github.zero9178.mlirods.language.COMMENTS
import com.intellij.lang.PsiBuilder
import com.intellij.lang.PsiBuilderUtil
import com.intellij.lang.WhitespacesAndCommentsBinder
import com.intellij.lang.WhitespacesBinders
import com.intellij.lang.folding.CustomFoldingProvider
import com.intellij.lang.parser.GeneratedParserUtilBase
import com.intellij.psi.TokenType
import com.intellij.psi.tree.TokenSet

class TableGenParserUtil {
    companion object {

        /**
         * Elements whose variables cannot be referenced from outside of them. Notably does not contain 'defset', which
         * does not introduce a scope.
         */
        private val LOCAL_SCOPES = TokenSet.create(
            TableGenTypes.CLASS_STATEMENT,
            TableGenTypes.DEF_STATEMENT,
            TableGenTypes.FOREACH_STATEMENT,
            TableGenTypes.IF_STATEMENT,
            TableGenTypes.LET_STATEMENT,
            TableGenTypes.MULTICLASS_STATEMENT,
        )

        /**
         * Right binder making the otherwise empty documentation extend to its last comment.
         */
        @JvmField
        val DOC_COMMENT_RIGHT_BINDER: WhitespacesAndCommentsBinder = WhitespacesBinders.trailingCommentsBinder(COMMENTS)

        /**
         * Returns true if [comment] is the start or end of a custom folding region.
         */
        private fun isFoldingRegionMarker(comment: String) = CustomFoldingProvider.getAllProviders().any {
            it.isCustomRegionStart(comment) || it.isCustomRegionEnd(comment)
        }

        /**
         * Returns the binder making the element started by [marker] start at the comments documenting it, if any.
         *
         * An element starting with a documented element, e.g. the body of an 'if', requires the binder as well: an
         * element cannot start before the one containing it.
         */
        @JvmStatic
        fun docCommentOwnerBinder(builder: PsiBuilder, marker: PsiBuilder.Marker): WhitespacesAndCommentsBinder {
            // The binder only gets to see the tokens following the start of the containing element, which is not enough
            // to decide what is documentation. The number of tokens to bind is therefore determined upfront.
            val count = docCommentTokenCount(builder, marker.startIndex - builder.rawTokenIndex())
            if (count == 0) return WhitespacesBinders.DEFAULT_LEFT_BINDER

            return WhitespacesAndCommentsBinder { tokens, _, _ -> (tokens.size - count).coerceAtLeast(0) }
        }

        /**
         * Same as [docCommentOwnerBinder] but for a 'defvar', which is only documented if not local to a scope.
         */
        @JvmStatic
        fun defvarDocCommentOwnerBinder(builder: PsiBuilder, marker: PsiBuilder.Marker): WhitespacesAndCommentsBinder =
            if (inLocalScope(builder, 0)) WhitespacesBinders.DEFAULT_LEFT_BINDER
            else docCommentOwnerBinder(builder, marker)

        /**
         * External parsing rule matching if variables defined at the current position cannot be referenced from the top
         * level. Consumes nothing.
         */
        @JvmStatic
        fun inLocalScope(builder: PsiBuilder, @Suppress("UNUSED_PARAMETER") level: Int): Boolean =
            generateSequence(GeneratedParserUtilBase.ErrorState.get(builder).currentFrame) { it.parentFrame }
                .any { it.elementType in LOCAL_SCOPES }

        /**
         * External parsing rule matching if the current token is preceded by comments documenting the element starting
         * at it. Consumes nothing.
         */
        @JvmStatic
        fun docComment(builder: PsiBuilder, @Suppress("UNUSED_PARAMETER") level: Int): Boolean {
            // Make sure any preprocessor directives in front of the token have been processed.
            return builder.tokenType != null && docCommentTokenCount(builder, 0) != 0
        }

        /**
         * Returns the number of tokens from the first comment documenting the element starting at the token [start] up
         * to that token or 0 if there is no such comment. Token positions are relative to the current one.
         *
         * These are the comments of the contiguous comment block ending on the line directly above the element. A blank
         * line detaches a comment block from the element, and a comment sharing a line with preceding code trails that
         * code rather than documenting the element. The markers of folding regions end the block as well: they concern
         * more than the element, and are only matched with each other if none of them is part of an element.
         */
        private fun docCommentTokenCount(builder: PsiBuilder, start: Int): Int {
            fun text(token: Int) = PsiBuilderUtil.rawTokenText(builder, token)

            fun isWhitespace(token: Int) = builder.rawLookup(token) == TokenType.WHITE_SPACE

            fun startsLine(token: Int) = builder.rawLookup(token - 1) == null || isWhitespace(token - 1) &&
                    (text(token - 1).contains('\n') || builder.rawLookup(token - 2) == null)

            var first = start
            // Each comment of the block must be separated from what follows it by exactly one line break.
            while (isWhitespace(first - 1) && text(first - 1).count { it == '\n' } == 1) {
                val comment = first - 2
                if (builder.rawLookup(comment) !in COMMENTS || !startsLine(comment)) break
                if (isFoldingRegionMarker(text(comment).toString())) break

                first = comment
            }
            return start - first
        }

        /**
         * External parsing rule implementing the subset of 'value' that object names support.
         */
        @JvmStatic
        fun objectName(builder: PsiBuilder, level: Int): Boolean {
            if (!GeneratedParserUtilBase.recursion_guard_(builder, level, "objectName")) return false

            GeneratedParserUtilBase.addVariant(builder, "<value>")
            var result: Boolean
            val marker =
                GeneratedParserUtilBase.enter_section_(builder, level, GeneratedParserUtilBase._NONE_, "<value>")
            result = TableGenParser.integer_value_node(builder, level + 1)
            if (!result) result = TableGenParser.string_value_node(builder, level + 1)
            if (!result) result = TableGenParser.bool_value_node(builder, level + 1)
            if (!result) result = TableGenParser.undef_value_node(builder, level + 1)
            if (!result) result = TableGenParser.list_init_value_node(builder, level + 1)
            if (!result) result = TableGenParser.dag_init_value_node(builder, level + 1)
            if (!result) result = TableGenParser.class_instantiation_value_node(builder, level + 1)
            if (!result) result = TableGenParser.identifier_value_node(builder, level + 1)
            if (!result) result = TableGenParser.cond_operator_value_node(builder, level + 1)
            if (!result) result = TableGenParser.foreach_operator_value_node(builder, level + 1)
            if (!result) result = TableGenParser.foldl_operator_value_node(builder, level + 1)
            if (!result) result = TableGenParser.bang_operator_value_node(builder, level + 1)
            val pinned = result

            result = result && objectNamePostfix(builder, level + 1)

            GeneratedParserUtilBase.exit_section_(builder, level, marker, null, result, pinned, null)
            return result || pinned
        }

        private fun objectNamePostfix(builder: PsiBuilder, level: Int): Boolean {
            if (!GeneratedParserUtilBase.recursion_guard_(builder, level, "objectNamePostfix")) return false

            while (true) {
                val marker =
                    GeneratedParserUtilBase.enter_section_(builder, level, GeneratedParserUtilBase._LEFT_, null)
                if (GeneratedParserUtilBase.nextTokenIs(builder, TableGenTypes.HASHTAG)) {
                    run {
                        val marker =
                            GeneratedParserUtilBase.enter_section_(builder, level, GeneratedParserUtilBase._NONE_)
                        val result = GeneratedParserUtilBase.consumeToken(builder, TableGenTypes.HASHTAG)

                        objectName(builder, level + 1)

                        GeneratedParserUtilBase.exit_section_(builder, level, marker, result, result, null)
                    }
                    GeneratedParserUtilBase.exit_section_(
                        builder, level, marker, TableGenTypes.CONCAT_VALUE_NODE, true, true, null
                    )
                } else if (TableGenParser.field_access_value_node_suffix(builder, level + 1)) {
                    GeneratedParserUtilBase.exit_section_(
                        builder, level, marker, TableGenTypes.FIELD_ACCESS_VALUE_NODE, true, true, null
                    )
                } else if (TableGenParser.slice_access_value_node_suffix(builder, level + 1)) {
                    GeneratedParserUtilBase.exit_section_(
                        builder, level, marker, TableGenTypes.SLICE_ACCESS_VALUE_NODE, true, true, null
                    )
                } else {
                    GeneratedParserUtilBase.exit_section_(builder, level, marker, null, false, false, null)
                    break
                }
            }
            return true
        }
    }
}