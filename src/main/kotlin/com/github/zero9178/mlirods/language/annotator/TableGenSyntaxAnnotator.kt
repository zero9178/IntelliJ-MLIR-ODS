package com.github.zero9178.mlirods.language.annotator

import com.github.zero9178.mlirods.MyBundle
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.generated.psi.TableGenAbstractClassRef
import com.github.zero9178.mlirods.language.generated.psi.TableGenBangOperatorValueNode
import com.github.zero9178.mlirods.language.generated.psi.TableGenClassStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenForeachStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenIfStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenMulticlassStatement
import com.github.zero9178.mlirods.language.generated.psi.TableGenSwitchOperatorValueNode
import com.github.zero9178.mlirods.language.psi.TableGenBlockComment
import com.github.zero9178.mlirods.language.psi.TableGenTypeArgument
import com.github.zero9178.mlirods.language.psi.impl.LetMode
import com.github.zero9178.mlirods.language.psi.impl.TableGenAbstractLetItem
import com.intellij.lang.annotation.HighlightSeverity
import com.intellij.openapi.project.DumbAware
import com.intellij.openapi.util.TextRange
import com.intellij.psi.PsiComment
import com.intellij.psi.PsiWhiteSpace
import com.intellij.psi.util.endOffset
import com.intellij.psi.util.parentOfType
import com.intellij.psi.util.startOffset

private val ANNOTATIONS = arrayOf(
    addAnnotationFor { element: TableGenBlockComment, holder ->
        if (element.isClosed) return@addAnnotationFor

        // Only flag the opening, not the whole remainder of the file that the comment extends over.
        holder.newAnnotation(HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.unterminatedComment"))
            .range(element.openingDelimiterRange).create()
    },
    addAnnotationFor { element: TableGenBangOperatorValueNode, holder ->
        val operator = element.operator
        if (operator == null) {
            // Flag bang operators that are not one of the operators known to TableGen.
            holder.newAnnotation(
                HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.unknownBangOperator", element.operatorName)
            ).range(element.bangOperator).create()
            return@addAnnotationFor
        }

        // Flag a known operator that is given the wrong number of operands.
        val arity = operator.arity
        val count = element.valueNodeList.size
        if (count in arity) return@addAnnotationFor

        val message = when {
            arity.first == arity.last -> MyBundle.message(
                "tableGen.syntax.bangOperator.argCount.exactly", element.operatorName, arity.first, count
            )

            arity.last == Int.MAX_VALUE -> MyBundle.message(
                "tableGen.syntax.bangOperator.argCount.atLeast", element.operatorName, arity.first, count
            )

            else -> MyBundle.message(
                "tableGen.syntax.bangOperator.argCount.range", element.operatorName, arity.first, arity.last, count
            )
        }
        holder.newAnnotation(HighlightSeverity.ERROR, message).range(element).create()
    },
    /**
     * Flags a known operator whose '<type>' argument is either missing (e.g. '!cast(x)') or given even though the
     * operator does not take one (e.g. '!add<int>(1, 2)').
     */
    addAnnotationFor { element: TableGenBangOperatorValueNode, holder ->
        when ((element.operator ?: return@addAnnotationFor).typeArgument) {
            TableGenTypeArgument.REQUIRED -> if (element.typeNode == null) holder.newAnnotation(
                HighlightSeverity.ERROR,
                MyBundle.message("tableGen.syntax.bangOperator.missingTypeArgument", element.operatorName)
            ).range(element.bangOperator).create()

            TableGenTypeArgument.DISALLOWED -> element.typeArgumentRange?.let {
                holder.newAnnotation(
                    HighlightSeverity.ERROR,
                    MyBundle.message("tableGen.syntax.bangOperator.unexpectedTypeArgument", element.operatorName)
                ).range(it).create()
            }

            TableGenTypeArgument.OPTIONAL -> {}
        }
    },
    addAnnotationFor { element: TableGenAbstractLetItem, holder ->
        val letModeIdentifier = element.letModeIdentifier
        if (letModeIdentifier != null && element.letMode == null)
            holder.newAnnotation(
                HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.invalidLetMode", letModeIdentifier.text)
            ).range(letModeIdentifier).create()
    },
    /**
     * Flags a 'let' that both appends or prepends and assigns to a bit range (e.g. 'let append b{0} = 1'): TableGen
     * only concatenates whole values.
     */
    addAnnotationFor { element: TableGenAbstractLetItem, holder ->
        val letMode = element.letMode ?: return@addAnnotationFor
        val lBrace = element.lBrace ?: return@addAnnotationFor
        val rBrace = element.rBrace

        val modeName = when (letMode) {
            LetMode.Append -> "append"
            LetMode.Prepend -> "prepend"
        }
        holder.newAnnotation(
            HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.letModeWithBitRange", modeName)
        ).range(TextRange(lBrace.startOffset, (rBrace ?: lBrace).endOffset)).create()
    },
    /**
     * Verifies the grammar invariants of a `!switch` operator: there must be at least one `case : value` pair, every
     * clause but the last must be such a pair, and the last clause must be the mandatory default value (a clause without
     * a `:`).
     */
    addAnnotationFor { element: TableGenSwitchOperatorValueNode, holder ->
        val clauses = element.switchClauseList
        if (clauses.isEmpty()) return@addAnnotationFor

        // Besides the trailing default value, at least one 'case : value' pair is mandatory.
        if (clauses.none { it.hasColon }) holder.newAnnotation(
            HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.switch.missingCase")
        ).range(element).create()

        clauses.forEachIndexed { index, clause ->
            val isLast = index == clauses.lastIndex
            if (isLast) {
                // The trailing argument is the default and must therefore not have a ':'.
                if (clause.hasColon) holder.newAnnotation(
                    HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.switch.missingDefault")
                ).range(clause).create()
            } else {
                // Every non-trailing argument is a 'case : value' pair and must have a ':'.
                if (!clause.hasColon) holder.newAnnotation(
                    HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.switch.misplacedDefault")
                ).range(clause).create()
            }
        }
    },
    addAnnotationFor { element: TableGenAbstractClassRef, holder ->
        // First drop all positional arguments, followed by all named arguments.
        // If any arguments remain after, then there must have been a positional argument after a named argument.
        element.argValueItemList.asSequence().dropWhile {
            it.isPositionalArgument
        }.dropWhile {
            it.isNamedArgument
        }.firstOrNull()?.let {
            holder.newAnnotation(
                HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.positionalAfterNamed")
            ).range(it).create()
        }
    },
    /**
     * Flags a multiclass whose braces enclose no statement, which TableGen rejects.
     */
    addAnnotationFor { element: TableGenMulticlassStatement, holder ->
        val lBrace = element.lBrace ?: return@addAnnotationFor
        val rBrace = element.rBrace ?: return@addAnnotationFor
        val isEmpty = generateSequence(lBrace.nextSibling) { it.nextSibling }.takeWhile { it != rBrace }.all {
            it is PsiWhiteSpace || it is PsiComment
        }
        if (isEmpty) holder.newAnnotation(
            HighlightSeverity.ERROR, MyBundle.message("tableGen.syntax.emptyMulticlass")
        ).range(TextRange(lBrace.startOffset, rBrace.endOffset)).create()
    },
    /**
     * Flags a class statement nested within a multiclass, 'foreach' or 'if' statement. TableGen only allows classes
     * at the top level or within 'let' and 'defset' statements.
     */
    addAnnotationFor { element: TableGenClassStatement, holder ->
        val message = when {
            element.parentOfType<TableGenMulticlassStatement>() != null -> "tableGen.syntax.classInMulticlass"
            element.parentOfType<TableGenForeachStatement>() != null -> "tableGen.syntax.classInForeach"
            element.parentOfType<TableGenIfStatement>() != null -> "tableGen.syntax.classInIf"
            else -> return@addAnnotationFor
        }
        val keyword = element.node.findChildByType(TableGenTypes.CLASS)?.psi ?: return@addAnnotationFor
        val end = element.identifier ?: keyword
        holder.newAnnotation(HighlightSeverity.ERROR, MyBundle.message(message))
            .range(TextRange(keyword.startOffset, end.endOffset)).create()
    },
)

internal class TableGenSyntaxAnnotator : TableGenAnnotator(ANNOTATIONS.asIterable()), DumbAware
