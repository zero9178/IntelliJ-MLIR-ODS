package com.github.zero9178.mlirods.language

import com.intellij.psi.tree.IElementType
import com.intellij.psi.tree.TokenSet
import org.jetbrains.annotations.NonNls
import com.github.zero9178.mlirods.language.generated.TableGenTypes

class TableGenTokenType(@NonNls debugName: String) : IElementType(debugName, TableGenLanguage.INSTANCE)

class TableGenElementType(@NonNls debugName: String) : IElementType(debugName, TableGenLanguage.INSTANCE)

val COMMENTS = TokenSet.create(TableGenTypes.LINE_COMMENT, TableGenTypes.BLOCK_COMMENT)
val LINE_STRING_LITERALS = TokenSet.create(TableGenTypes.LINE_STRING_LITERAL, TableGenTypes.LINE_STRING_LITERAL_BAD)

val STRING_LITERALS = TokenSet.create(
    TableGenTypes.BLOCK_STRING_LITERAL,
    TableGenTypes.LINE_STRING_LITERAL,
    TableGenTypes.LINE_STRING_LITERAL_BAD
)
val KEYWORDS = TokenSet.create(
    TableGenTypes.ASSERT,
    TableGenTypes.BIT,
    TableGenTypes.BITS,
    TableGenTypes.CLASS,
    TableGenTypes.CODE,
    TableGenTypes.DAG,
    TableGenTypes.DEF,
    TableGenTypes.DUMP,
    TableGenTypes.ELSE,
    TableGenTypes.FALSE,
    TableGenTypes.FOREACH,
    TableGenTypes.DEFM,
    TableGenTypes.DEFSET,
    TableGenTypes.DEFTYPE,
    TableGenTypes.DEFVAR,
    TableGenTypes.FIELD,
    TableGenTypes.IF,
    TableGenTypes.IN,
    TableGenTypes.INCLUDE,
    TableGenTypes.INT,
    TableGenTypes.LET,
    TableGenTypes.LIST,
    TableGenTypes.MULTICLASS,
    TableGenTypes.STRING,
    TableGenTypes.THEN,
    TableGenTypes.TRUE,
)
val PUNCTUATION = TokenSet.create(
    TableGenTypes.PLUS,
    TableGenTypes.MINUS,
    TableGenTypes.LBRACKET,
    TableGenTypes.RBRACKET,
    TableGenTypes.LBRACE,
    TableGenTypes.RBRACE,
    TableGenTypes.LANGLE,
    TableGenTypes.RANGLE,
    TableGenTypes.LPAREN,
    TableGenTypes.RPAREN,
    TableGenTypes.COMMA,
    TableGenTypes.COLON,
    TableGenTypes.SEMICOLON,
    TableGenTypes.DOT,
    TableGenTypes.ELLIPSE,
    TableGenTypes.EQUALS,
    TableGenTypes.QUESTION_MARK,
    TableGenTypes.HASHTAG,
)
val PREPROCESSOR_TOKENS = TokenSet.create(
    TableGenTypes.HASHTAG_IFDEF,
    TableGenTypes.HASHTAG_IFNDEF,
    TableGenTypes.HASHTAG_ELSE,
    TableGenTypes.HASHTAG_DEFINE,
    TableGenTypes.HASHTAG_ENDIF,
)
val BANG_OPERATORS = TokenSet.create(
    TableGenTypes.BANG_OPERATOR,
    TableGenTypes.BANG_COND,
    TableGenTypes.BANG_FILTER,
    TableGenTypes.BANG_FOREACH,
    TableGenTypes.BANG_FOLDL,
    TableGenTypes.BANG_SWITCH,
    TableGenTypes.BANG_SORT,
)

/**
 * Elements whose '{' and '}' surround a body of items or statements, as opposed to those surrounding bits.
 */
val BODY_OWNERS = TokenSet.create(
    TableGenTypes.CLASS_STATEMENT,
    TableGenTypes.DEF_STATEMENT,
    TableGenTypes.DEFSET_STATEMENT,
    TableGenTypes.FOREACH_STATEMENT,
    TableGenTypes.IF_BODY,
    TableGenTypes.LET_STATEMENT,
    TableGenTypes.MULTICLASS_STATEMENT,
)

/**
 * Statements and body items, the elements of the syntax tree which are scope items.
 */
val STATEMENTS = TokenSet.create(
    TableGenTypes.ASSERT_STATEMENT,
    TableGenTypes.CLASS_STATEMENT,
    TableGenTypes.DEF_STATEMENT,
    TableGenTypes.DEFM_STATEMENT,
    TableGenTypes.DEFSET_STATEMENT,
    TableGenTypes.DEFTYPE_STATEMENT,
    TableGenTypes.DEFVAR_STATEMENT,
    TableGenTypes.DUMP_STATEMENT,
    TableGenTypes.FIELD_BODY_ITEM,
    TableGenTypes.FOREACH_STATEMENT,
    TableGenTypes.IF_STATEMENT,
    TableGenTypes.LET_BODY_ITEM,
    TableGenTypes.LET_STATEMENT,
    TableGenTypes.MULTICLASS_STATEMENT,
    TableGenTypes.OTHERS_STATEMENT,
)

/**
 * The preprocessor directives, including 'include'.
 */
val DIRECTIVES = TokenSet.create(
    TableGenTypes.DEFINE_DIRECTIVE,
    TableGenTypes.ELSE_DIRECTIVE,
    TableGenTypes.ENDIF_DIRECTIVE,
    TableGenTypes.IFDEF_IFNDEF_DIRECTIVE,
    TableGenTypes.INCLUDE_DIRECTIVE,
)

/**
 * Preprocessor directives and the code they disable, neither of which is part of the program.
 */
val PREPROCESSING = TokenSet.orSet(DIRECTIVES, TokenSet.create(TableGenTypes.SKIPPED_CODE_BLOCK))
