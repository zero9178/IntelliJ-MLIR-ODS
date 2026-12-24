package com.github.zero9178.mlirods.language.documentation

import com.github.zero9178.mlirods.language.BANG_OPERATORS
import com.github.zero9178.mlirods.language.TableGenLanguage
import com.github.zero9178.mlirods.language.psi.TableGenBangOperator
import com.intellij.codeInsight.lookup.LookupElement
import com.intellij.lang.documentation.DocumentationMarkup
import com.intellij.markdown.utils.doc.DocMarkdownToHtmlConverter
import com.intellij.model.Pointer
import com.intellij.openapi.project.Project
import com.intellij.platform.backend.documentation.DocumentationResult
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.DocumentationTargetProvider
import com.intellij.platform.backend.documentation.LookupElementDocumentationTargetProvider
import com.intellij.platform.backend.presentation.TargetPresentation
import com.intellij.psi.PsiFile
import com.intellij.psi.util.elementType

/**
 * The description of a bang operator in the TableGen Programmer's Reference: the [signatures] it can be written with
 * and their [description] in Markdown.
 */
private class BangOperatorEntry(val signatures: List<String>, val description: String)

private const val PROG_REF_URL = "https://llvm.org/docs/TableGen/ProgRef.html#appendix-a-bang-operators"

/**
 * Returns [signature] as written in the Programmer's Reference, i.e. Markdown with the operands in italics, as plain
 * TableGen text with a single space after every comma that does not end an optional part.
 */
private fun plainSignature(signature: String): String = signature
    .replace(Regex("[`*\\\\]"), "")
    .replace(Regex("\\(\\s+"), "(")
    .replace(Regex(",(?=[^\\s\\]])"), ", ")
    .trim()

/**
 * The entries of the Programmer's Reference by the name of the operator they describe. Operators that can be called
 * in several ways, like '!range', have an entry for each.
 */
private val bangOperatorEntries: Map<String, List<BangOperatorEntry>> by lazy {
    val lines = BangOperatorEntry::class.java.getResource("/documentation/BangOperators.md")!!.readText().lines()
    val operatorName = Regex("^`(![a-z]+)")
    buildList {
        var index = 0
        while (index < lines.size) {
            val name = operatorName.find(lines[index])?.groupValues?.get(1)
            if (name == null) {
                index++
                continue
            }

            val signatures = lines[index].split(" --or-- ").map(::plainSignature)
            index++
            // The description is a definition list item: its first line starts with ': ', all others are indented.
            val body = mutableListOf<String>()
            while (index < lines.size && !operatorName.containsMatchIn(lines[index]) &&
                !lines[index].startsWith("#")
            ) {
                body += lines[index].removePrefix(": ").removePrefix("  ")
                index++
            }
            add(name to BangOperatorEntry(signatures, body.joinToString("\n").trim()))
        }
    }.groupBy({ it.first }, { it.second })
}

/**
 * Renders the definition section of the documentation of [entries]: all signatures the operator can be called with.
 */
private fun StringBuilder.appendSignatures(project: Project, entries: List<BangOperatorEntry>) {
    append(DocumentationMarkup.DEFINITION_START)
    appendHighlightedLines(project, entries.flatMap { it.signatures }.joinToString("\n"))
    append(DocumentationMarkup.DEFINITION_END)
}

/**
 * Documentation of a bang operator, taken from the TableGen Programmer's Reference.
 */
internal class TableGenBangOperatorDocumentationTarget(
    private val project: Project,
    private val operator: TableGenBangOperator,
) : DocumentationTarget {
    private val entries: List<BangOperatorEntry>
        get() = bangOperatorEntries[operator.operatorName].orEmpty()

    override fun createPointer(): Pointer<out DocumentationTarget> = Pointer.hardPointer(this)

    override fun computePresentation(): TargetPresentation =
        TargetPresentation.builder(operator.operatorName).presentation()

    override fun computeDocumentationHint(): String = buildString { appendSignatures(project, entries) }

    override fun computeDocumentation(): DocumentationResult {
        val entries = entries
        val html = buildString {
            appendSignatures(project, entries)
            // Which description belongs to which signature is only apparent if each is preceded by its signatures.
            val markdown = if (entries.size == 1) entries.single().description
            else entries.joinToString("\n\n") { entry ->
                entry.signatures.joinToString("\n\n") { "`$it`" } + "\n\n" + entry.description
            }
            append(DocumentationMarkup.CONTENT_START)
            append(DocMarkdownToHtmlConverter.convert(project, markdown, TableGenLanguage.INSTANCE))
            append(DocumentationMarkup.CONTENT_END)
        }
        return DocumentationResult.documentation(html).externalUrl(PROG_REF_URL)
    }

    override fun equals(other: Any?): Boolean =
        other is TableGenBangOperatorDocumentationTarget && other.project == project && other.operator == operator

    override fun hashCode(): Int = operator.hashCode()
}

/**
 * Provides the documentation of the bang operator at an offset, which is also found if the offset is right behind it.
 */
internal class TableGenBangOperatorDocumentationTargetProvider : DocumentationTargetProvider {
    override fun documentationTargets(file: PsiFile, offset: Int): List<DocumentationTarget> {
        val token = sequenceOf(offset, offset - 1).firstNotNullOfOrNull { candidate ->
            file.findElementAt(candidate)?.takeIf { it.elementType in BANG_OPERATORS }
        } ?: return emptyList()
        val operator = TableGenBangOperator.fromOperatorName(token.text) ?: return emptyList()
        return listOf(TableGenBangOperatorDocumentationTarget(file.project, operator))
    }
}

/**
 * Provides the documentation of bang operators offered by completion.
 */
internal class TableGenBangOperatorLookupDocumentationTargetProvider : LookupElementDocumentationTargetProvider {
    override fun documentationTarget(psiFile: PsiFile, element: LookupElement, offset: Int): DocumentationTarget? =
        (element.`object` as? TableGenBangOperator)?.let {
            TableGenBangOperatorDocumentationTarget(psiFile.project, it)
        }
}
