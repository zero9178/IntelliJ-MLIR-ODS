package com.github.zero9178.mlirods.language.format

import com.github.zero9178.mlirods.language.BODY_OWNERS
import com.github.zero9178.mlirods.language.COMMENTS
import com.github.zero9178.mlirods.language.DIRECTIVES
import com.github.zero9178.mlirods.language.PREPROCESSING
import com.github.zero9178.mlirods.language.STATEMENTS
import com.github.zero9178.mlirods.language.generated.TableGenTypes.*
import com.intellij.formatting.Block
import com.intellij.formatting.ChildAttributes
import com.intellij.formatting.Indent
import com.intellij.lang.ASTNode
import com.intellij.lang.tree.util.children
import com.intellij.lang.tree.util.parents
import com.intellij.openapi.util.TextRange
import com.intellij.psi.TokenType
import com.intellij.psi.codeStyle.CommonCodeStyleSettings
import com.intellij.psi.formatter.common.AbstractBlock
import com.intellij.psi.impl.source.tree.TreeUtil
import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet

/**
 * Constructs within which the body of a 'let' statement is never at the top level.
 */
private val NESTING_STATEMENTS = TokenSet.andNot(BODY_OWNERS, TokenSet.create(LET_STATEMENT))

/**
 * Tokens followed by a body, which consists of a single statement if there is no brace.
 */
internal val BODY_INTRODUCERS = TokenSet.create(IN, THEN, ELSE)

/**
 * Returns the documentation this element starts with, if any. It is part of the innermost element it documents, and
 * therefore also of any element starting with that one.
 */
private fun ASTNode.leadingDocComment() =
    generateSequence(firstChildNode) { it.firstChildNode }.firstOrNull { it.elementType == DOC_COMMENT }

/**
 * Offset of the first token of this element that is not part of its documentation. A file starts at its first character
 * regardless of any documentation.
 */
private val ASTNode.codeStartOffset: Int
    get() {
        val doc = leadingDocComment().takeIf { treeParent != null } ?: return startOffset
        // Always followed by the line break separating the documentation from what it documents.
        return TreeUtil.skipElements(doc.treeNext, TokenSet.WHITE_SPACE)?.startOffset ?: startOffset
    }

/**
 * What all blocks of a file share.
 */
internal class TableGenBlockContext(private val text: String, settings: CommonCodeStyleSettings) {
    val spacing = TableGenSpacing(settings)

    private val tabSize = settings.indentOptions?.TAB_SIZE ?: 1

    private fun lineStart(offset: Int) = text.lastIndexOf('\n', offset - 1) + 1

    /**
     * Whether only whitespace precedes [offset] on its line.
     */
    fun startsLine(offset: Int): Boolean {
        var index = offset - 1
        while (index >= 0 && text[index] != '\n') {
            if (!text[index].isWhitespace()) return false
            index--
        }
        return true
    }

    /**
     * Returns the width of the whitespace at the start of the line containing [offset].
     */
    fun indentOfLine(offset: Int): Int {
        var column = 0
        for (index in lineStart(offset)..<text.length) {
            when (text[index]) {
                ' ' -> column++
                '\t' -> column += tabSize - column % tabSize
                else -> break
            }
        }
        return column
    }
}

/**
 * Block of an element of the syntax tree.
 *
 * Only statements, the comments between them and the '}' of their bodies are indented. All other lines continue a
 * statement, and are moved along with it such that its layout remains as written.
 *
 * Documentation is not part of the block of the element it documents but precedes it, just like any other comment.
 */
internal class TableGenBlock(
    node: ASTNode,
    private val context: TableGenBlockContext,
    private val indent: Indent,
) : AbstractBlock(node, null, null) {
    private val type: IElementType get() = node.elementType

    override fun getIndent() = indent

    override fun getTextRange() = TextRange(node.codeStartOffset, node.startOffset + node.textLength)

    override fun isLeaf() = node.firstChildNode == null || type == SKIPPED_CODE_BLOCK || type == TokenType.ERROR_ELEMENT

    override fun getSpacing(child1: Block?, child2: Block) =
        if (child1 == null) null
        else context.spacing.between(this, child1 as TableGenBlock, child2 as TableGenBlock)

    override fun buildChildren(): List<Block> {
        if (isLeaf) return emptyList()

        // Already part of a surrounding block if this block starts with it.
        val ownDocComment = if (isFile) null else node.leadingDocComment()
        val children = node.children().filter { it.elementType != DOC_COMMENT }.flatMap { child ->
            val docComment = child.leadingDocComment()?.takeIf { it != ownDocComment }
            docComment?.children().orEmpty() + child
        }

        var isInBraces = false
        return children.filter { it.elementType != TokenType.WHITE_SPACE && it.textLength > 0 }.map { child ->
            val childOffset = child.codeStartOffset
            val childType = child.elementType
            if (childType == RBRACE) isInBraces = false
            val childIndent = when {
                // The spaces in front of a directive are part of it, making any indent add to them.
                childType in DIRECTIVES -> Indent.getAbsoluteNoneIndent()
                !context.startsLine(childOffset) -> Indent.getNoneIndent()
                isFile || isInBraces || childType in STATEMENTS -> bodyIndent(isInBraces)
                childType == RBRACE && type in BODY_OWNERS -> Indent.getNoneIndent()
                // The statement within is what is indented.
                childType == IF_BODY && child.firstChildNode.elementType != LBRACE -> Indent.getNoneIndent()
                else -> indentAsWritten(childOffset)
            }
            if (childType == LBRACE && type in BODY_OWNERS) isInBraces = true
            TableGenBlock(child, context, childIndent)
        }.toList()
    }

    private val isFile get() = node.treeParent == null

    /**
     * Returns the indent of the statements which are children of this block.
     */
    private fun bodyIndent(isInBraces: Boolean): Indent {
        // What follows a 'let' without braces is on the same level as it, as is everything in one at the top level.
        val isIndented = !isFile &&
                (type != LET_STATEMENT || isInBraces && TreeUtil.findParent(node, NESTING_STATEMENTS) != null)
        return if (isIndented) Indent.getNormalIndent() else Indent.getNoneIndent()
    }

    /**
     * Returns the indent of the line containing [offset] relative to the line the formatter computes indents from,
     * which is that of the innermost surrounding element starting one.
     */
    private fun indentAsWritten(offset: Int): Indent {
        val parent = node.parents(withSelf = true).firstOrNull { context.startsLine(it.codeStartOffset) }
        val parentIndent = parent?.let { context.indentOfLine(it.codeStartOffset) } ?: 0
        return Indent.getSpaceIndent(context.indentOfLine(offset) - parentIndent)
    }

    override fun getChildAttributes(newChildIndex: Int): ChildAttributes {
        val before = subBlocks.take(newChildIndex).map { (it as TableGenBlock).node }
            .filter { it.elementType !in COMMENTS && it.elementType !in PREPROCESSING }
        val last = before.lastOrNull()
        val isInBraces = type in BODY_OWNERS &&
                before.lastOrNull { it.elementType == LBRACE || it.elementType == RBRACE }?.elementType == LBRACE
        val indent = when {
            isFile || last == null || isInBraces || last.elementType in BODY_INTRODUCERS -> bodyIndent(isInBraces)
            else -> indentAsWritten(last.startOffset + last.textLength - 1)
        }
        return ChildAttributes(indent, null)
    }
}
