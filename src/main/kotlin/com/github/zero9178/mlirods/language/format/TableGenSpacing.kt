package com.github.zero9178.mlirods.language.format

import com.github.zero9178.mlirods.language.BANG_OPERATORS
import com.github.zero9178.mlirods.language.BODY_OWNERS
import com.github.zero9178.mlirods.language.COMMENTS
import com.github.zero9178.mlirods.language.KEYWORDS
import com.github.zero9178.mlirods.language.PREPROCESSING
import com.github.zero9178.mlirods.language.STATEMENTS
import com.github.zero9178.mlirods.language.generated.TableGenTypes.*
import com.intellij.formatting.Spacing
import com.intellij.formatting.SpacingBuilder
import com.intellij.lang.ASTNode
import com.intellij.psi.TokenType
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.impl.source.tree.TreeUtil
import com.intellij.psi.tree.TokenSet

// Large enough to never remove anything while still being a number the formatter can handle.
private const val ANY = 10_000

private val BRACES = TokenSet.create(LBRACE, RBRACE)

/**
 * Ranges of bits and list elements, such as '1-0' and '0...3'.
 */
private val RANGES = TokenSet.create(BIT_RANGE, SLICE_ELEMENT_RANGE)

/**
 * Rules for the spaces within a line. Rules earlier in the list take precedence. Line breaks are neither added nor
 * removed by any of them.
 */
private fun createSpacingBuilder(settings: CommonCodeStyleSettings) = SpacingBuilder(settings)
    .before(TokenSet.create(SEMICOLON, COMMA)).exactly(0)
    .after(COMMA).exactly(1)
    .around(EQUALS).exactly(1)
    .aroundInside(COLON, DAG_ARG).exactly(0)
    // Parent class lists.
    .aroundInside(COLON, TokenSet.create(CLASS_STATEMENT, DEF_STATEMENT, DEFM_STATEMENT, MULTICLASS_STATEMENT)).exactly(1)
    // Clauses of '!cond' and '!switch'.
    .before(COLON).exactly(0)
    .after(COLON).exactly(1)
    .around(HASHTAG).exactly(1)
    .aroundInside(TokenSet.create(MINUS, ELLIPSE), RANGES).exactly(0)
    // Brackets.
    .before(LANGLE).exactly(0)
    .withinPair(LANGLE, RANGLE).exactly(0)
    .withinPair(LBRACKET, RBRACKET).exactly(0)
    .withinPair(LPAREN, RPAREN).exactly(0)
    .between(BANG_OPERATORS, LPAREN).exactly(0)
    // Braces, which surround bits if not a body.
    .between(LBRACE, RBRACE).exactly(0)
    .aroundInside(BRACES, BODY_OWNERS).exactly(1)
    .withinPair(LBRACE, RBRACE).exactly(0)
    // Keywords and names.
    .after(KEYWORDS).exactly(1)
    .before(BODY_INTRODUCERS).exactly(1)
    .beforeInside(IDENTIFIER, TokenSet.create(TEMPLATE_ARG_DECL, FIELD_BODY_ITEM, DEFSET_STATEMENT)).exactly(1)
    .between(STATEMENTS, STATEMENTS).exactly(1)

private fun SpacingBuilder.RuleBuilder.exactly(spaces: Int) = spacing(spaces, spaces, 0, true, ANY)

/**
 * Whitespace between the elements of a file. Whitespace no rule applies to is left as written.
 */
internal class TableGenSpacing(settings: CommonCodeStyleSettings) {
    private val builder = createSpacingBuilder(settings)

    fun between(parent: TableGenBlock, left: TableGenBlock, right: TableGenBlock): Spacing? {
        val l = left.node.elementType
        val r = right.node.elementType
        return when {
            // Code which was not parsed stays where its author put it.
            r == TokenType.ERROR_ELEMENT || r == SKIPPED_CODE_BLOCK -> Spacing.getReadOnlySpacing()
            l in PREPROCESSING || r in PREPROCESSING -> null
            // Code which was commented out stays in the first column.
            r in COMMENTS -> Spacing.createKeepingFirstColumnSpacing(0, ANY, true, ANY)
            l in COMMENTS -> null
            // '[{' would start a code block.
            l == LBRACKET && TreeUtil.findFirstLeaf(right.node)?.elementType == LBRACE -> null
            needsSpaces(parent.node) -> null
            else -> builder.getSpacing(parent, left, right)
        }
    }

    /**
     * Whether [node] is a range such as '1 - 0x0'. TableGen lexes '-0' as a number, making '1-0x0' invalid.
     */
    private fun needsSpaces(node: ASTNode) = node.elementType in RANGES && node.findChildByType(MINUS) != null &&
            node.lastChildNode.chars.let { it.startsWith("0x") || it.startsWith("0b") }
}
