package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.generated.psi.TableGenDefStatement
import com.github.zero9178.mlirods.language.psi.TableGenBangOperator
import com.intellij.lang.documentation.DocumentationMarkup
import com.intellij.lang.documentation.ide.IdeDocumentationTargetProvider
import com.intellij.model.Pointer
import com.intellij.openapi.application.readAction
import com.intellij.platform.backend.documentation.DocumentationData
import com.intellij.platform.backend.documentation.DocumentationTarget
import com.intellij.platform.backend.documentation.impl.resolveLinkToTarget
import com.intellij.psi.util.PsiTreeUtil
import com.intellij.testFramework.DumbModeTestUtils
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

class DocumentationTest : BasePlatformTestCase() {

    /**
     * Returns the documentation target the IDE shows at the caret, if any.
     */
    private fun targetAtCaret(): DocumentationTarget? {
        val targets = IdeDocumentationTargetProvider.getInstance(project)
            .documentationTargets(myFixture.editor, myFixture.file, myFixture.caretOffset)
        assertTrue("expected at most one documentation target, got $targets", targets.size <= 1)
        return targets.firstOrNull()
    }

    /**
     * Returns the documentation target the IDE shows at the caret in [code], if any.
     */
    private fun targetAtCaret(code: String): DocumentationTarget? {
        myFixture.configureByText("test.td", code)
        return targetAtCaret()
    }

    /**
     * Returns the documentation HTML [target] renders. Like the platform does, it is computed in a read action of a
     * coroutine off the EDT.
     */
    private fun computeHtml(target: DocumentationTarget?): String? {
        var html: String? = null
        awaitOffEdt {
            html = readAction { (target?.computeDocumentation() as? DocumentationData)?.html }
        }
        return html
    }

    /**
     * Returns the documentation HTML shown at the caret in [code].
     */
    private fun docAtCaret(code: String): String? = computeHtml(targetAtCaret(code))

    /**
     * Returns the element of the documentation section with the given [cssClass].
     */
    private fun section(html: String?, cssClass: String): Element {
        assertNotNull(html)
        val sections = Jsoup.parse(html!!).select("div.$cssClass")
        assertSize(1, sections)
        return sections.single()
    }

    /**
     * Returns the text of the documentation section with the given [cssClass] with all markup stripped and any
     * whitespace collapsed.
     */
    private fun sectionText(html: String?, cssClass: String): String =
        section(html, cssClass).text().replace('\u00a0', ' ').replace(Regex("\\s+"), " ").trim()

    private fun contentText(html: String?): String = sectionText(html, DocumentationMarkup.CLASS_CONTENT)

    private fun assertContent(html: String?, vararg contents: String) {
        val text = contentText(html)
        contents.forEach {
            assertTrue("expected \"$it\" within:\n$html", text.contains(it))
        }
    }

    private fun definitionText(html: String?): String = sectionText(html, DocumentationMarkup.CLASS_DEFINITION)

    private fun assertDefinition(html: String?, definition: String) {
        val text = definitionText(html)
        assertTrue("expected definition \"$definition\" within:\n$html", text.contains(definition))
    }

    /**
     * Returns the labels of the hyperlinks within the definition section of [html] in order.
     */
    private fun definitionLinks(html: String?): List<String> =
        section(html, DocumentationMarkup.CLASS_DEFINITION).select("a").map { it.text() }

    /**
     * Returns the documentation HTML shown after clicking the hyperlink labelled [label] within the definition section
     * of the documentation of [target].
     */
    private fun followLink(target: DocumentationTarget, label: String): String? {
        val html = computeHtml(target)
        val link = section(html, DocumentationMarkup.CLASS_DEFINITION).select("a").single { it.text() == label }
        val pointer = target.createPointer()
        var linked: Pointer<out DocumentationTarget>? = null
        awaitOffEdt {
            linked = resolveLinkToTarget(pointer, link.attr("href"))
        }
        assertNotNull("expected \"$label\" to lead to documentation within:\n$html", linked)
        return computeHtml(linked!!.dereference())
    }

    /**
     * Returns the documentation HTML shown after clicking the hyperlink labelled [label] within the documentation
     * shown at the caret in [code].
     */
    private fun followLinkAtCaret(code: String, label: String): String? = followLink(targetAtCaret(code)!!, label)

    private fun assertNoContent(html: String?) {
        assertNotNull(html)
        val content = Jsoup.parse(html!!).select("div.${DocumentationMarkup.CLASS_CONTENT}")
        assertTrue("expected no content within:\n$html", content.isEmpty())
    }

    fun `test class documentation`() {
        val html = docAtCaret(
            """
                // Doc line one.
                // Doc line two.
                class Base;

                class Derived : Ba<caret>se;
            """.trimIndent()
        )
        assertDefinition(html, "class Base")
        assertContent(html, "Doc line one. Doc line two.")
    }

    fun `test def documentation`() {
        val html = docAtCaret(
            """
                // A def.
                def bar {
                    int x = 0;
                }
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertDefinition(html, "def bar")
        assertContent(html, "A def.")
    }

    fun `test defvar documentation`() {
        val html = docAtCaret(
            """
                // The answer.
                defvar value = 42;
                defvar other = val<caret>ue;
            """.trimIndent()
        )
        assertDefinition(html, "defvar value = 42")
        assertContent(html, "The answer.")
    }

    fun `test defvar within defset documentation`() {
        val html = docAtCaret(
            """
                class A;
                defset list<A> l = {
                    // The answer.
                    defvar value = 42;
                }
                defvar other = val<caret>ue;
            """.trimIndent()
        )
        assertContent(html, "The answer.")
    }

    fun `test comment above local defvar is not doc`() {
        val scopes = listOf(
            "class A", "def a", "multiclass M", "foreach i = [1] in", "if true then", "let x = 1 in",
        )
        for (scope in scopes) {
            val html = docAtCaret(
                """
                    $scope {
                        // Implementation comment.
                        defvar value = 42;
                        defvar other = val<caret>ue;
                    }
                """.trimIndent()
            )
            assertDefinition(html, "defvar value = 42")
            assertNoContent(html)
        }
    }

    fun `test defvar documentation shows its type`() {
        val html = docAtCaret(
            """
                defvar value = 42;
                defvar other = val<caret>ue;
            """.trimIndent()
        )
        assertEquals("defvar value = 42 of type int", definitionText(html))
    }

    fun `test defvar type links to the classes within it`() {
        val code = """
            // Op doc.
            class Op;
            def op : Op;
            class B {
                Op o = op;
            }
            defvar ops = [B<>.o];
            defvar other = o<caret>ps;
        """.trimIndent()
        assertDefinition(docAtCaret(code), "of type list<Op>")
        assertContent(followLinkAtCaret(code, "Op"), "Op doc.")
    }

    fun `test unknown defvar type is not shown`() {
        val html = docAtCaret(
            """
                def op;
                defvar v = !getdagop((op));
                defvar w = <caret>v;
            """.trimIndent()
        )
        assertEquals("defvar v = !getdagop((op))", definitionText(html))
    }

    fun `test defvar type is not shown in dumb mode`() {
        myFixture.configureByText(
            "test.td", """
                def op;
                defvar value = op;
                defvar other = val<caret>ue;
            """.trimIndent()
        )
        DumbModeTestUtils.runInDumbModeSynchronously(project) {
            assertEquals("defvar value = op", definitionText(computeHtml(targetAtCaret())))
        }
    }

    fun `test foreach iterator documentation shows its type`() {
        val html = docAtCaret(
            """
                foreach i = ["a", "b"] in {
                    def a#<caret>i;
                }
            """.trimIndent()
        )
        assertEquals("foreach i = [\"a\", \"b\"] of type string", definitionText(html))
    }

    fun `test comments within definition are not part of it`() {
        val html = docAtCaret(
            """
                foreach
                    // Not documentation.
                    i = [1, /* comment */ 2] in {
                    def a#<caret>i;
                }
            """.trimIndent()
        )
        // Compare without collapsing whitespace, as the definition is shown preformatted.
        assertEquals(
            "foreach i = [1, 2]\n  of type int", section(html, DocumentationMarkup.CLASS_DEFINITION).wholeText().trim()
        )
    }

    fun `test foreach iterator over a range list is an integer`() {
        val html = docAtCaret(
            """
                foreach i = {0-3, 5} in {
                    def a#<caret>i;
                }
            """.trimIndent()
        )
        assertEquals("foreach i = {0-3, 5} of type int", definitionText(html))
    }

    fun `test bang operator iterator documentation shows its type`() {
        val html = docAtCaret(
            """
                defvar l = !foreach(x, ["a"], !strconcat(<caret>x, "b"));
            """.trimIndent()
        )
        assertEquals("!foreach(x, [\"a\"], ...) of type string", definitionText(html))
    }

    fun `test foldl accumulator documentation shows its type`() {
        val html = docAtCaret(
            """
                defvar s = !foldl(0, [1, 2], acc, x, !add(a<caret>cc, x));
            """.trimIndent()
        )
        assertEquals("!foldl(0, [1, 2], acc, x, ...) of type int", definitionText(html))
    }

    fun `test field documentation`() {
        val html = docAtCaret(
            """
                class B {
                    // Field doc.
                    int j = 0;
                }
                defvar l = B<>.<caret>j
            """.trimIndent()
        )
        assertDefinition(html, "int j = 0")
        assertDefinition(html, "in class B")
        assertContent(html, "Field doc.")
    }

    fun `test field with composite initializer is elided`() {
        val html = docAtCaret(
            """
                class B {
                    // Field doc.
                    list<int> l = [1, 2];
                }
                defvar v = B<>.<caret>l
            """.trimIndent()
        )
        assertDefinition(html, "list<int> l = ...")
        assertDefinition(html, "in class B")
    }

    fun `test field in def`() {
        val html = docAtCaret(
            """
                def bar {
                    // Field doc.
                    string s = "value";
                }
                defvar v = bar.<caret>s
            """.trimIndent()
        )
        assertDefinition(html, "string s = \"value\"")
        assertDefinition(html, "in def bar")
    }

    fun `test def parent template arguments are elided`() {
        val html = docAtCaret(
            """
                class Op<int x>;
                // Doc.
                def foo : Op<4>;
                defvar v = f<caret>oo;
            """.trimIndent()
        )
        assertDefinition(html, "def foo : Op<...>")
    }

    fun `test class keeps own template arguments and elides parent ones`() {
        val html = docAtCaret(
            """
                class Op<int x>;
                // Doc.
                class Foo<int y> : Op<y>;
                class Bar : F<caret>oo<4>;
            """.trimIndent()
        )
        assertDefinition(html, "class Foo<int y> : Op<...>")
    }

    fun `test template argument default values are elided`() {
        val html = docAtCaret(
            """
                // Doc.
                class Op<int x = 4, string s = "abc">;
                class Bar : O<caret>p<>;
            """.trimIndent()
        )
        assertDefinition(html, "class Op<int x, string s>")
        assertFalse(definitionText(html).contains("="))
    }

    fun `test parent without template arguments is not elided`() {
        val html = docAtCaret(
            """
                class Op;
                // Doc.
                def foo : Op;
                defvar v = f<caret>oo;
            """.trimIndent()
        )
        assertDefinition(html, "def foo : Op")
        assertFalse(definitionText(html).contains("Op<...>"))
    }

    fun `test multiclass documentation`() {
        val html = docAtCaret(
            """
                multiclass Base<int x> {
                    def _b;
                }

                // Multiclass doc.
                multiclass M<caret>c<int x> : Base<x> {
                    def _a;
                }
            """.trimIndent()
        )
        assertDefinition(html, "multiclass Mc<int x> : Base<...>")
        assertContent(html, "Multiclass doc.")
    }

    fun `test blank line detaches comment`() {
        val html = docAtCaret(
            """
                // Not doc.

                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertNoContent(html)
    }

    fun `test trailing comment of previous statement is not doc`() {
        val html = docAtCaret(
            """
                def foo; // trailing
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertNoContent(html)
    }

    fun `test blank comment line separates paragraphs`() {
        val html = docAtCaret(
            """
                // Para one.
                //
                // Para two.
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Para one.", "Para two.")
    }

    fun `test triple slash comments`() {
        val html = docAtCaret(
            """
                /// Doc.
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Doc.")
    }

    fun `test block comment documentation`() {
        val html = docAtCaret(
            """
                /* Block doc. */
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Block doc.")
    }

    fun `test multi line block comment documentation`() {
        val html = docAtCaret(
            """
                /* Line one.
                 * Line two.
                 */
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Line one. Line two.")
    }

    fun `test blank line within comment block splits it`() {
        val html = docAtCaret(
            """
                // Detached.

                // Doc.
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Doc.")
        assertFalse(html!!.contains("Detached."))
    }

    fun `test comment above field in body`() {
        val html = docAtCaret(
            """
                class B {
                    // Field doc.
                    int j = 0;
                }
                defvar l = B<>.<caret>j
            """.trimIndent()
        )
        assertContent(html, "Field doc.")
    }

    fun `test definition is syntax highlighted`() {
        val html = docAtCaret(
            """
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        val spans = section(html, DocumentationMarkup.CLASS_DEFINITION).select("span")
        assertTrue("expected highlighting spans within:\n$html", spans.isNotEmpty())
    }

    fun `test special characters in comment`() {
        val html = docAtCaret(
            """
                // Value of a & b < c.
                def bar;
                defvar v = ba<caret>r;
            """.trimIndent()
        )
        assertContent(html, "Value of a & b < c.")
        // The special characters must be escaped in the HTML rather than appear literally.
        assertTrue("expected escaped characters within:\n$html", html!!.contains("&amp;"))
    }

    fun `test documentation target presentation`() {
        myFixture.configureByText(
            "test.td", """
                class Foo;
                class Bar : F<caret>oo;
            """.trimIndent()
        )
        val presentation = targetAtCaret()!!.computePresentation()
        assertEquals("Foo", presentation.presentableText)
        assertNotNull(presentation.icon)
    }

    fun `test documented anonymous def is navigated to at its keyword`() {
        myFixture.configureByText("test.td", "class Foo;\n// Doc.\ndef : Foo;")
        val def = PsiTreeUtil.findChildOfType(myFixture.file, TableGenDefStatement::class.java)!!
        assertEquals(myFixture.file.text.indexOf("def"), def.textOffset)
    }

    fun `test multiclass target presentation`() {
        val target = targetAtCaret(
            """
                multiclass M<caret>c {
                    def _a;
                }
            """.trimIndent()
        )
        val presentation = target!!.computePresentation()
        assertEquals("Mc", presentation.presentableText)
        assertNotNull(presentation.icon)
    }

    fun `test parent class links to its documentation`() {
        val html = followLinkAtCaret(
            """
                // Op doc.
                class Op<int x>;
                class Foo<int y> : Op<y>;
                class Bar : F<caret>oo<4>;
            """.trimIndent(), "Op"
        )
        assertDefinition(html, "class Op<int x>")
        assertContent(html, "Op doc.")
    }

    fun `test def parent classes link to their documentation`() {
        val code = """
            // A doc.
            class A;
            // B doc.
            class B;
            def foo : A, B;
            defvar v = f<caret>oo;
        """.trimIndent()
        assertContent(followLinkAtCaret(code, "A"), "A doc.")
        assertContent(followLinkAtCaret(code, "B"), "B doc.")
    }

    fun `test multiclass parent links to its documentation`() {
        val html = followLinkAtCaret(
            """
                // Base doc.
                multiclass Base<int x> {
                    def _b;
                }

                multiclass M<caret>c<int x> : Base<x> {
                    def _a;
                }
            """.trimIndent(),
            "Base"
        )
        assertDefinition(html, "multiclass Base<int x>")
        assertContent(html, "Base doc.")
    }

    fun `test class of template argument type links to its documentation`() {
        val html = followLinkAtCaret(
            """
                // Op doc.
                class Op;
                class Foo<list<Op> ops>;
                class Bar : F<caret>oo<[]>;
            """.trimIndent(), "Op"
        )
        assertContent(html, "Op doc.")
    }

    fun `test class link leads to the definition rather than a declaration`() {
        val html = followLinkAtCaret(
            """
                class A;
                // Definition doc.
                class A {
                    int x = 0;
                }
                def foo : A;
                defvar v = f<caret>oo;
            """.trimIndent(), "A"
        )
        assertContent(html, "Definition doc.")
    }

    fun `test field links to its type and record`() {
        val code = """
            // Op doc.
            class Op;
            // B doc.
            class B {
                Op o = ?;
            }
            defvar v = B<>.<caret>o;
        """.trimIndent()
        assertContent(followLinkAtCaret(code, "Op"), "Op doc.")
        assertContent(followLinkAtCaret(code, "B"), "B doc.")
    }

    fun `test deftype documentation`() {
        val html = docAtCaret(
            """
                // Alias doc.
                deftype Ints = list<int>;
                class B {
                    In<caret>ts i = [];
                }
            """.trimIndent()
        )
        assertEquals("deftype Ints = list<int>", definitionText(html))
        assertContent(html, "Alias doc.")
    }

    fun `test deftype links to the classes within its type`() {
        val code = """
            // Op doc.
            class Op;
            deftype Ops = list<Op>;
            class B {
                Op<caret>s o = [];
            }
        """.trimIndent()
        assertEquals("deftype Ops = list<Op>", definitionText(docAtCaret(code)))
        assertContent(followLinkAtCaret(code, "Op"), "Op doc.")
    }

    fun `test field links to the type alias of its type`() {
        val html = followLinkAtCaret(
            """
                // Alias doc.
                deftype Ints = list<int>;
                class B {
                    Ints i = [];
                }
                defvar v = B<>.<caret>i;
            """.trimIndent(), "Ints"
        )
        assertContent(html, "Alias doc.")
    }

    // Naming both a class and an alias is an error TableGen reports; the latest of them is assumed to be meant.
    fun `test type links to the type alias following a class of the same name`() {
        val html = followLinkAtCaret(
            """
                class Foo;
                // Alias doc.
                deftype Foo = int;
                class B {
                    Foo i = 0;
                }
                defvar v = B<>.<caret>i;
            """.trimIndent(), "Foo"
        )
        assertContent(html, "Alias doc.")
    }

    fun `test field initializer links to its documentation`() {
        val html = followLinkAtCaret(
            """
                class Op;
                // The default.
                def defaultOp : Op;
                class B {
                    Op o = defaultOp;
                }
                defvar v = B<>.<caret>o;
            """.trimIndent(), "defaultOp"
        )
        assertContent(html, "The default.")
    }

    fun `test defvar value links to its documentation`() {
        val code = """
            // Op doc.
            class Op<int x> {
                // Field doc.
                int f = x;
            }
            // Foo doc.
            def foo : Op<1>;
            defvar value = !listconcat([foo.f], [Op<2>.f]);
            defvar other = val<caret>ue;
        """.trimIndent()
        assertEquals(listOf("foo", "f", "Op", "f"), definitionLinks(docAtCaret(code)))
        assertContent(followLinkAtCaret(code, "foo"), "Foo doc.")
        assertContent(followLinkAtCaret(code, "Op"), "Op doc.")
    }

    fun `test linked names keep their position within the definition`() {
        val html = docAtCaret(
            """
                class Op<int x>;
                class A;
                // Doc.
                class Foo<Op y, int z> : Op<z>, A;
                class Bar : F<caret>oo<?, 4>;
            """.trimIndent()
        )
        assertEquals("class Foo<Op y, int z> : Op<...>, A", definitionText(html))
        assertEquals(listOf("Op", "Op", "A"), definitionLinks(html))
    }

    fun `test linked names have the color of an identifier rather than of a link`() {
        val html = docAtCaret(
            """
                class A;
                class <caret>B : A;
            """.trimIndent()
        )
        val link = section(html, DocumentationMarkup.CLASS_DEFINITION).select("a").single()
        assertTrue("expected an explicit color within:\n$html", link.select("span").attr("style").contains("color:"))
    }

    fun `test field record keeps its own line after a linked initializer`() {
        val html = docAtCaret(
            """
                class Op;
                def defaultOp : Op;
                class B {
                    // Field doc.
                    Op o = defaultOp;
                }
                defvar v = B<>.<caret>o;
            """.trimIndent()
        )
        val definition = section(html, DocumentationMarkup.CLASS_DEFINITION).wholeText().replace('\u00a0', ' ')
        assertTrue(
            "expected a line break before the record within:\n$html",
            definition.contains("Op o = defaultOp\n  in class B")
        )
    }

    fun `test unresolved and undocumented names are not linked`() {
        val code = """
            class F{0}oo<int x> : Unknown {
                int y = x;
            }
            defvar v = Foo<1>.{1}y;
        """.trimIndent()
        assertEquals(listOf("Foo"), definitionLinks(docAtCaret(code.replace("{0}", "").replace("{1}", "<caret>"))))
        assertEmpty(definitionLinks(docAtCaret(code.replace("{0}", "<caret>").replace("{1}", ""))))
    }

    fun `test bang operator documentation`() {
        val html = docAtCaret("defvar sum = !fo<caret>ldl(0, [1, 2], acc, i, !add(acc, i));")
        assertDefinition(html, "!foldl(init, list, acc, var, expr)")
        assertContent(html, "This operator performs a left-fold over the items in list.")
    }

    fun `test bang operator documentation behind operator`() {
        assertDefinition(docAtCaret("defvar sum = !add<caret>(1, 2);"), "!add(a, b, ...)")
    }

    fun `test bang operator with several signatures`() {
        val getdagop = docAtCaret("def ins;\ndefvar op = !getdag<caret>op((ins));")
        assertDefinition(getdagop, "!getdagop(dag) !getdagop<type>(dag)")

        // Each description is preceded by the signatures it is about.
        val range = docAtCaret("defvar r = !ran<caret>ge(4);")
        assertDefinition(range, "!range([start,] end[, step]) !range(list)")
        assertContent(range, "!range(list) Equivalent to !range(0, !size(list)).")
    }

    fun `test unknown bang operator has no documentation`() {
        assertNull(targetAtCaret("defvar r = !unk<caret>nown(4);"))
    }

    fun `test completion documents every bang operator`() {
        myFixture.configureByText("test.td", "defvar r = !<caret>")
        val lookups = myFixture.completeBasic()
        assertSize(TableGenBangOperator.entries.size, lookups)
        lookups.forEach { lookup ->
            val target = IdeDocumentationTargetProvider.getInstance(project)
                .documentationTargets(myFixture.editor, myFixture.file, lookup).singleOrNull()
            assertNotNull("expected documentation of ${lookup.lookupString}", target)
            val html = computeHtml(target)
            assertTrue(
                "expected a signature of ${lookup.lookupString} within:\n$html",
                Regex(Regex.escape(lookup.lookupString) + "[<(]").containsMatchIn(definitionText(html))
            )
            assertFalse("expected a description of ${lookup.lookupString}", contentText(html).isBlank())
        }
    }

    fun `test comment line resembling folding region start`() {
        val html = docAtCaret(
            """
            class A {
              // Note that this method is invoked after all the
              // region ops are verified.
              bit <caret>hasRegionVerifier = 0;
            }
            """.trimIndent()
        )
        assertContent(html, "Note that this method is invoked after all the region ops are verified.")
    }
}
