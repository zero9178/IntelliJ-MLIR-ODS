package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.TableGenLanguage
import com.github.zero9178.mlirods.language.TableGenParameterNameInlayHintsProvider
import com.intellij.codeInsight.hints.declarative.InlayHintsProviderFactory
import com.intellij.testFramework.utils.inlays.declarative.DeclarativeInlayHintsProviderTestCase

class ParameterNameInlayHintsTest : DeclarativeInlayHintsProviderTestCase() {

    /**
     * Checks that the hints in [code], written as `/*<# hint #>*/` at their position, are exactly the ones shown with
     * only the options in [enabledOptions] enabled.
     */
    private fun doTest(code: String, vararg enabledOptions: String) {
        val provider = InlayHintsProviderFactory.getProviderInfo(TableGenLanguage.INSTANCE, "tableGen.parameter.hints")!!
        val options = provider.options.associate { it.id to (it.id in enabledOptions) }
        assertContainsElements(options.keys, *enabledOptions)
        doTestProvider("test.td", code.trimIndent(), TableGenParameterNameInlayHintsProvider(), options)
    }

    private fun doTestPreview(name: String, vararg enabledOptions: String) = doTest(
        javaClass.getResource("/inlayProviders/tableGen.parameter.hints/$name.td")!!.readText(), *enabledOptions
    )

    fun `test parameter names of parent class`() = doTest(
        """
        class I<bits<8> opcode, string asmString, list<string> preds> {
          bits<8> Opcode = opcode;
          string AsmString = asmString;
          list<string> Predicates = preds;
        }
        def MOV8mr : I</*<# opcode = #>*/0x88, /*<# asmString = #>*/"mov{b}", /*<# preds = #>*/["HasAVX"]>;
        """
    )

    fun `test parameter names of class instantiation`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        defvar p = Pair</*<# first = #>*/1, /*<# second = #>*/!add(1, 2)>;
        """
    )

    fun `test named arguments have no parameter name`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        def p : Pair</*<# first = #>*/1, second = 2>;
        def q : Pair<second = 1, first = 2>;
        """
    )

    fun `test argument referring to the same name has no parameter name`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        class Wrapper<int first, int other> {
          Pair pair = Pair<first, /*<# second = #>*/other>;
          int second = other;
        }
        def w : Wrapper</*<# first = #>*/1, /*<# other = #>*/2>;
        def p : Pair</*<# first = #>*/w.pair.sum, w.second>;
        defvar first = 3;
        def q : Pair<first, /*<# second = #>*/first>;
        """
    )

    fun `test parameter names of multiclass references`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        multiclass M<int lhs, int rhs> {
          def _x : Pair</*<# first = #>*/lhs, /*<# second = #>*/rhs>;
        }
        class Range<int begin, int end> {
          int size = !sub(end, begin);
        }
        multiclass N<int low, int high> : M</*<# lhs = #>*/low, rhs = high>;
        defm d : M</*<# lhs = #>*/1, /*<# rhs = #>*/2>;
        defm e : N</*<# low = #>*/3, /*<# high = #>*/4>, Range</*<# begin = #>*/5, /*<# end = #>*/6>;
        """
    )

    fun `test only template argument has no parameter name`() = doTest(
        """
        class C<int value> {
          int x = value;
        }
        multiclass M<int base> {
          def _x : C<!add(base, 1)>;
        }
        def c : C<1>;
        defvar v = C<2>;
        defm d : M<3>;
        """
    )

    fun `test single argument passed to multiple template arguments has parameter name`() = doTest(
        """
        class Pair<int first, int second = 0> {
          int sum = !add(first, second);
        }
        def p : Pair</*<# first = #>*/1>;
        """
    )

    fun `test single character name is not shown`() = doTest(
        """
        class C<int a, int bc, int d> {
          int sum = !add(a, bc, d);
        }
        def c : C<1, /*<# bc = #>*/2, 3>;
        """
    )

    fun `test argument preceded by block comment has no parameter name`() = doTest(
        """
        class Triple<int first, int second, int third> {
          int sum = !add(first, second, third);
        }
        def a : Triple</*first=*/1, /*second=*/ 2, /* third = */
                       3>;
        def b : Triple</*other=*/1, /*<# second = #>*/2, /*<# third = #>*/3>;
        def c : Triple</*first*/1, /* the second */ 2, /*0*/3>;
        """
    )

    fun `test other comments do not affect parameter name`() = doTest(
        """
        class Triple<int first, int second, int third> {
          int sum = !add(first, second, third);
        }
        def a : Triple</*<# first = #>*/1, /*<# second = #>*/2, // third
                       /*<# third = #>*/3>;
        def b : Triple</*<# first = #>*/1/*first=*/, /*<# second = #>*/2, /*<# third = #>*/3>;
        """
    )

    fun `test arguments without template argument have no parameter name`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        def p : Pair</*<# first = #>*/1, /*<# second = #>*/2, 3>;
        def d : Unknown<1, 2>;
        """
    )

    fun `test positional argument after named argument`() = doTest(
        """
        class Pair<int first, int second>;
        def p : Pair<first = 1, /*<# second = #>*/2>;
        """
    )

    fun `test reference of same name option`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        class Wrapper<int first, int other> {
          Pair pair = Pair</*<# first = #>*/first, /*<# second = #>*/other>;
        }
        """,
        "same.name"
    )

    fun `test only template argument option`() = doTest(
        """
        class C<int value> {
          int x = value;
        }
        multiclass M<int base> {
          def _x : C</*<# value = #>*/!add(base, 1)>;
        }
        def c : C</*<# value = #>*/1>;
        defm d : M</*<# base = #>*/3>;
        """,
        "single.template.argument"
    )

    fun `test single character name option`() = doTest(
        """
        class C<int a, int bc, int d> {
          int sum = !add(a, bc, d);
        }
        def c : C</*<# a = #>*/1, /*<# bc = #>*/2, /*<# d = #>*/3>;
        """,
        "single.character.name"
    )

    fun `test argument preceded by block comment option`() = doTest(
        """
        class Pair<int first, int second> {
          int sum = !add(first, second);
        }
        def p : Pair</*first=*//*<# first = #>*/1, /*<# second = #>*/2>;
        """,
        "argument.comment"
    )

    fun `test hint left out for multiple reasons requires all options`() {
        doTest(
            """
            class C<int a> {
              int x = a;
            }
            def c : C<1>;
            """,
            "single.template.argument"
        )
        doTest(
            """
            class C<int a> {
              int x = a;
            }
            def c : C</*<# a = #>*/1>;
            """,
            "single.template.argument", "single.character.name"
        )
    }

    fun `test preview`() = doTestPreview("preview")

    fun `test option previews`() {
        for (option in listOf("same.name", "single.template.argument", "single.character.name", "argument.comment")) {
            doTestPreview(option, option)
        }
    }
}
