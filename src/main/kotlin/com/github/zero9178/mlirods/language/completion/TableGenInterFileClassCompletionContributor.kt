package com.github.zero9178.mlirods.language.completion

import com.github.zero9178.mlirods.index.ALL_CLASSES_INDEX
import com.github.zero9178.mlirods.index.ALL_DEFTYPES_INDEX
import com.github.zero9178.mlirods.index.processVisibleElements
import com.github.zero9178.mlirods.language.generated.TableGenTypes
import com.github.zero9178.mlirods.language.generated.psi.TableGenTypeIdentifierNode
import com.github.zero9178.mlirods.language.psi.TableGenClassReference
import com.github.zero9178.mlirods.language.psi.TableGenTypeIdentifierReference
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.intellij.codeInsight.completion.CompletionContributor
import com.intellij.codeInsight.completion.CompletionParameters
import com.intellij.codeInsight.completion.CompletionProvider
import com.intellij.codeInsight.completion.CompletionResultSet
import com.intellij.patterns.PlatformPatterns
import com.intellij.patterns.StandardPatterns
import com.intellij.util.ProcessingContext

/**
 * Completion contributor suggesting class statements and, where a type is expected, type aliases of included files as
 * well.
 */
internal class TableGenInterFileCompletionContributor : CompletionContributor() {
    init {
        extend(
            null,
            PlatformPatterns.psiElement(TableGenTypes.IDENTIFIER).withParent(
                StandardPatterns.or(
                    PlatformPatterns.psiElement().withReference(TableGenClassReference::class.java),
                    PlatformPatterns.psiElement().withReference(TableGenTypeIdentifierReference::class.java),
                    // Plain identifiers in values are treated as 'defs' due to the missing brackets.
                    // We need to also inject ourselves into identifier value lookup.
                    PlatformPatterns.psiElement(TableGenTypes.IDENTIFIER_VALUE_NODE),
                )
            ),
            object : CompletionProvider<CompletionParameters>() {
                override fun addCompletions(
                    parameters: CompletionParameters,
                    context: ProcessingContext,
                    result: CompletionResultSet
                ) {
                    // Completion is where the IDE enters: everything below resolves in the context the file derives
                    // from the include graph.
                    val position = parameters.position
                    val seenFrom = TableGenCompilationContext.activeFor(parameters.originalFile).at(position)

                    ALL_CLASSES_INDEX.processVisibleElements(0, seenFrom) {
                        // The classes of the file itself are suggested by the reference already.
                        if (!seenFrom.isInSameFile(it) && !TableGenClassReference.isOwnClassVariant(it, position))
                            result.addElement(createLookupElement(it, position))
                        !result.isStopped
                    }

                    // Only a type may name an alias.
                    if (position.parent !is TableGenTypeIdentifierNode) return

                    ALL_DEFTYPES_INDEX.processVisibleElements(0, seenFrom) {
                        // The aliases of the file itself are suggested by the reference already.
                        if (!seenFrom.isInSameFile(it)) result.addElement(createLookupElement(it, position))
                        !result.isStopped
                    }
                }
            }
        )
    }
}