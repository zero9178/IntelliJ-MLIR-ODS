package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.TableGenParameterNameInlayHintsProvider
import com.intellij.testFramework.utils.inlays.declarative.DeclarativeInlayHintsProviderTestCase

class ParameterNameInlayHintsTest : DeclarativeInlayHintsProviderTestCase() {

    /**
     * Checks that the hints in [code], written as `/*<# hint #>*/` at their position, are exactly the ones shown.
     */
    private fun doTest(code: String) =
        doTestProvider("test.td", code.trimIndent(), TableGenParameterNameInlayHintsProvider())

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
        class C<int a, int b> {
          int sum = !add(a, b);
        }
        multiclass M<int i, int j> {
          def _x : C</*<# a = #>*/i, /*<# b = #>*/j>;
        }
        class D<int c> {
          int y = c;
        }
        multiclass N<int k> : M</*<# i = #>*/k, j = 0>;
        defm d : M</*<# i = #>*/1, /*<# j = #>*/2>;
        defm e : N</*<# k = #>*/3>, D</*<# c = #>*/4>;
        """
    )

    fun `test arguments without template argument have no parameter name`() = doTest(
        """
        class C<int a> {
          int x = a;
        }
        def c : C</*<# a = #>*/1, 2>;
        def d : Unknown<1, 2>;
        """
    )

    fun `test positional argument after named argument`() = doTest(
        """
        class Pair<int first, int second>;
        def p : Pair<first = 1, /*<# second = #>*/2>;
        """
    )

    fun `test preview`() = doTestProvider(
        "preview.td",
        javaClass.getResource("/inlayProviders/tableGen.parameter.hints/preview.td")!!.readText(),
        TableGenParameterNameInlayHintsProvider()
    )
}
