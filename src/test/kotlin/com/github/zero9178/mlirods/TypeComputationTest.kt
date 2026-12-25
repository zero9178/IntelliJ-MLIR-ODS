package com.github.zero9178.mlirods


import com.github.zero9178.mlirods.language.generated.psi.TableGenDefvarStatement
import com.github.zero9178.mlirods.model.TableGenCompilationContext
import com.github.zero9178.mlirods.language.types.*
import com.intellij.psi.util.parentOfType
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TypeComputationTest : BasePlatformTestCase() {
    fun `test list single slice`() {
        doTest(
            """
            defvar x = [5];
            defvar <caret>v = x[0];
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test list multi slice`() {
        doTest(
            """
            defvar x = [5];
            defvar <caret>v = x[0, 1];
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test field access`() {
        doTest(
            """
            class Foo {
                string i = "";
            }
            def Bar {
                Foo foo = Foo<>;
            }
            defvar <caret>v = Bar.foo.i;
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test field access of def yields type of value`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            def D : Derived;
            def Bar {
                Foo foo = D;
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "D"
        )
    }

    fun `test field access of def yields type of class instantiation`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            def Bar {
                Foo foo = Derived<>;
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "Derived"
        )
    }

    fun `test field access of def yields type of inherited value`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            class Base {
                Foo foo = Derived<>;
            }
            def Bar : Base;
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "Derived"
        )
    }

    fun `test field access of def yields type of overriding let`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            class Other : Foo;
            def Bar {
                Foo foo = Derived<>;
                let foo = Other<>;
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "Other"
        )
    }

    fun `test field access of def resolves template arguments`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            def D : Derived;
            class Base<Foo f> {
                Foo foo = f;
            }
            def Bar : Base<D>;
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "D"
        )
    }

    fun `test field access of def yields list of value element type`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            def Bar {
                list<Foo> foo = [Derived<>, Derived<>];
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "list<Derived>"
        )
    }

    fun `test field access of def yields common list element type`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            class Other : Foo;
            def Bar {
                list<Foo> foo = [Derived<>, Other<>];
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "list<Foo>"
        )
    }

    fun `test field access of def with unknown list elements yields unknown element type`() {
        // The name of the def is computed and not resolved. The list holds records of any class deriving from 'Foo'.
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            foreach n = ["a"] in
              def n # "_computed" : Derived;
            def Bar {
                list<Foo> foo = [a_computed, Derived<>];
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "list<?>"
        )
    }

    fun `test field access of def with undef value yields declared type`() {
        doTestString(
            """
            class Foo;
            def Bar {
                Foo foo = ?;
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), "Foo"
        )
    }

    fun `test field access of def converts value to declared type`() {
        // Values other than records are converted to the declared type on assignment.
        doTest(
            """
            def Bar {
                bits<4> foo = 5;
            }
            defvar <caret>v = Bar.foo;
        """.trimIndent(), TableGenBitsType(4)
        )
    }

    fun `test field access of def enables access to fields of derived class`() {
        doTest(
            """
            class Foo;
            class Derived : Foo {
                string s = "";
            }
            def Bar {
                Foo foo = Derived<>;
            }
            defvar <caret>v = Bar.foo.s;
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test field access of class instance yields declared type`() {
        // Only the value of a 'def' is known, a template argument may be any record deriving from its class.
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            class Holder {
                Foo foo = Derived<>;
            }
            class C<Holder h> {
                defvar <caret>v = h.foo;
            }
        """.trimIndent(), "Foo"
        )
    }

    fun `test field access of def with cyclic values`() {
        // TableGen rejects the cycle. The values on it are unknown and so is the class of the records they would be.
        doTestString(
            """
            class Foo;
            def A {
                Foo f = B.g;
            }
            def B {
                Foo g = A.f;
            }
            defvar <caret>v = A.f;
        """.trimIndent(), "?"
        )
    }

    fun `test list init yields common element type`() {
        doTestString(
            """
            class Foo;
            class Derived : Foo;
            defvar <caret>v = [?, Derived<>, Foo<>];
        """.trimIndent(), "list<Foo>"
        )
    }

    fun `test concat`() {
        doTest(
            """
            defvar <caret>v = [5] # [3];
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test foreach iterable type`() {
        doTest(
            """
            defvar <caret>v = !foreach(a, [5], a);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test foreach result type`() {
        doTest(
            """
            defvar <caret>v = !foreach(a, [5], [5]);
        """.trimIndent(), TableGenListType(TableGenListType(TableGenIntType))
        )
    }

    fun `test foreach statement iterator over list`() {
        doTest(
            """
            foreach i = ["a"] in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test foreach statement iterator over list of lists`() {
        doTest(
            """
            defvar l = [[1]];
            foreach i = l in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test foreach statement iterator over range list`() {
        doTest(
            """
            foreach i = {0-1, 5} in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test foreach statement iterator over range`() {
        doTest(
            """
            foreach i = 0...1 in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test foreach statement iterator over single integer`() {
        doTest(
            """
            foreach i = 3 in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test foreach statement iterator over unknown value`() {
        doTest(
            """
            foreach i = unknown in {
                defvar <caret>v = i;
            }
        """.trimIndent(), TableGenUnknownType
        )
    }

    fun `test decimal literal`() {
        doTest(
            """
            defvar <caret>v = 10;
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test hex literal`() {
        doTest(
            """
            defvar <caret>v = 0xA;
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test binary literal has one bit per digit`() {
        doTest(
            """
            defvar <caret>v = 0b1010;
        """.trimIndent(), TableGenBitsType(4)
        )
    }

    fun `test binary literal counts leading zeroes`() {
        // The width follows the digits written, not the value they denote.
        doTest(
            """
            defvar <caret>v = 0b0001;
        """.trimIndent(), TableGenBitsType(4)
        )
    }

    fun `test bits init of binary literals`() {
        // Each binary literal contributes all of its bits, making this a 'bits<8>'.
        doTest(
            """
            defvar <caret>v = { 0b1010, 0b0101 };
        """.trimIndent(), TableGenBitsType(8)
        )
    }

    fun `test bits init of integers`() {
        // An integer contributes a single bit, unlike a binary literal.
        doTest(
            """
            defvar <caret>v = { 1, 0, 1 };
        """.trimIndent(), TableGenBitsType(3)
        )
    }

    fun `test foreach over dag`() {
        doTest(
            """
            defvar <caret>v = !foreach(a, (ins 5), "");
        """.trimIndent(), TableGenDagType
        )
    }

    fun `test foreach over dag ignores the body type`() {
        doTest(
            """
            defvar d = (ins 5);
            defvar <caret>v = !foreach(a, d, [a]);
        """.trimIndent(), TableGenDagType
        )
    }

    fun `test foldl`() {
        doTest(
            """
            defvar <caret>v = !foldl(0, [5], acc, i, i);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test sort`() {
        doTest(
            """
            defvar <caret>v = !sort(x, [5], x);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test filter`() {
        doTest(
            """
            defvar <caret>v = !filter(x, [5], x);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test cast`() {
        doTest(
            """
            defvar <caret>v = !cast<string>(5);
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test bool`() {
        doTest(
            """
            defvar <caret>v = true;
        """.trimIndent(), TableGenIntType
        )
    }


    fun `test undef`() {
        doTest(
            """
            defvar <caret>v = ?;
        """.trimIndent(), TableGenUndefType
        )
    }


    fun `test bits init`() {
        doTest(
            """
            defvar <caret>v = {1, 0, 1};
        """.trimIndent(), TableGenBitsType(3)
        )
    }

    fun `test bits init with bits operand`() {
        doTest(
            """
            class Foo {
                bits<4> b;
            }
            def Bar : Foo;
            defvar <caret>v = {Bar.b, 1};
        """.trimIndent(), TableGenBitsType(5)
        )
    }

    fun `test bits init with unknown operand`() {
        doTest(
            """
            defvar <caret>v = {undefined, 1};
        """.trimIndent(), TableGenBitsType(null)
        )
    }

    fun `test bit access single bit`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar <caret>v = b{2};
        """.trimIndent(), TableGenBitsType(1)
        )
    }

    fun `test bit access range`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar <caret>v = b{3-0};
        """.trimIndent(), TableGenBitsType(4)
        )
    }

    fun `test bit access multiple pieces`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar <caret>v = b{3...2, 0};
        """.trimIndent(), TableGenBitsType(3)
        )
    }

    /**
     * A single bit piece selects exactly one bit, regardless of whether the index itself can be determined.
     */
    fun `test bit access non constant single bit`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar <caret>v = b{undefined};
        """.trimIndent(), TableGenBitsType(1)
        )
    }

    fun `test bit access non constant range`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar <caret>v = b{undefined...0};
        """.trimIndent(), TableGenBitsType(null)
        )
    }

    /**
     * Range bounds need not be integer literals, they only have to fold to an integer. TableGen parses them with no
     * current record, so a global 'defvar' folds while template arguments and fields never do.
     */
    fun `test bit access range folds constant bounds`() {
        doTest(
            """
            defvar b = {1, 0, 1, 0};
            defvar i = 3;
            defvar <caret>v = b{i-0};
        """.trimIndent(), TableGenBitsType(4)
        )
    }

    fun `test cond`() {
        doTest(
            """
            defvar <caret>v = !cond(true: 1, false: 2);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test cond resolves to common type`() {
        doTest(
            """
            defvar <caret>v = !cond(true: [1], false: []);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test cond ignores undef`() {
        doTest(
            """
            defvar <caret>v = !cond(true: ?, false: "a");
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test switch`() {
        doTest(
            """
            defvar <caret>v = !switch(1, 1: "a", "b");
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test switch default only`() {
        doTest(
            """
            defvar <caret>v = !switch(1, 1: 2, 3);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test bang operator comparison yields bit`() {
        doTest(
            """
            defvar <caret>v = !eq(1, 2);
        """.trimIndent(), TableGenBitType
        )
    }

    fun `test bang operator arithmetic`() {
        doTest(
            """
            defvar <caret>v = !add(1, 2, 3);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test bang operator strconcat`() {
        doTest(
            """
            defvar <caret>v = !strconcat("a", "b");
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test bang operator size`() {
        doTest(
            """
            defvar <caret>v = !size([1, 2]);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test bang operator head`() {
        doTest(
            """
            defvar <caret>v = !head([[1]]);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator tail`() {
        doTest(
            """
            defvar <caret>v = !tail([1]);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator listsplat`() {
        doTest(
            """
            defvar <caret>v = !listsplat("a", 3);
        """.trimIndent(), TableGenListType(TableGenStringType)
        )
    }

    fun `test bang operator listflatten`() {
        doTest(
            """
            defvar <caret>v = !listflatten([[1], [2]]);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator listflatten of non lists`() {
        doTest(
            """
            defvar <caret>v = !listflatten([1, 2]);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator listconcat`() {
        doTest(
            """
            defvar <caret>v = !listconcat([1], []);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator range`() {
        doTest(
            """
            defvar <caret>v = !range(4);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator if`() {
        doTest(
            """
            defvar <caret>v = !if(true, "a", "b");
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test bang operator if resolves to common type`() {
        doTest(
            """
            defvar <caret>v = !if(true, [1], []);
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    fun `test bang operator subst`() {
        doTest(
            """
            defvar <caret>v = !subst("a", "b", "c");
        """.trimIndent(), TableGenStringType
        )
    }

    fun `test bang operator con yields dag`() {
        doTest(
            """
            def op;
            defvar <caret>v = !con((op 1), (op 2));
        """.trimIndent(), TableGenDagType
        )
    }

    fun `test bang operator getdagarg uses type argument`() {
        doTest(
            """
            def op;
            defvar <caret>v = !getdagarg<int>((op 1), 0);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test bang operator isa yields int`() {
        doTest(
            """
            class Foo;
            defvar <caret>v = !isa<Foo>(1);
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test bang operator instances yields list of type argument`() {
        doTestString(
            """
            class Foo;
            defvar <caret>v = !instances<Foo>();
        """.trimIndent(), "list<Foo>"
        )
    }

    fun `test bang operator getdagop without type argument`() {
        doTest(
            """
            def op;
            defvar <caret>v = !getdagop((op 1));
        """.trimIndent(), TableGenUnknownType
        )
    }

    fun `test unknown bang operator`() {
        doTest(
            """
            defvar <caret>v = !nonsense(1);
        """.trimIndent(), TableGenUnknownType
        )
    }

    // Every type is computed from the previous one. Requests are launched rather than called, making the depth a
    // matter of the heap rather than the stack.
    fun `test deep chain of types does not overflow the stack`() {
        doTest(
            buildString {
                appendLine("defvar v0 = [1];")
                for (i in 1..<5_000) appendLine("defvar v$i = v${i - 1};")
                appendLine("defvar <caret>v = v4999;")
            }.trim(), TableGenListType(TableGenIntType)
        )
    }

    // Whether 'D' can be used as a 'C0' depends on every class in between. Following a base class is launched rather
    // than called, making the depth of the hierarchy a matter of the heap rather than the stack.
    fun `test field holding deeply nested value does not overflow the stack`() {
        // TableGen rejects assigning the list to 'x'. The nesting of the value grows with every 'defvar'.
        val chain = (1..<5000).joinToString("\n") { "defvar a$it = [a${it - 1}];" }
        val type = typeAtCaret(
            """
            |defvar a0 = [1];
            |$chain
            |def T {
            |  int x = a4999;
            |}
            |defvar <caret>v = T.x;
        """.trimMargin(), onSmallStack = true
        )
        assertEquals(TableGenIntType, type)
    }

    fun `test common type of long class chain does not overflow the stack`() {
        val chain = (1..<1000).joinToString("\n") { "class C$it : C${it - 1};" }
        val type = typeAtCaret(
            """
            |class C0;
            |$chain
            |def D : C999;
            |defvar <caret>v = !if(1, D, C0<>);
        """.trimMargin(), onSmallStack = true
        )
        assertEquals("C0", type.toString())
    }

    fun `test deftype alias`() {
        doTest(
            """
            deftype Foo = int;
            class C {
                Foo x;
            }
            def D : C;
            defvar <caret>v = D.x;
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test deftype alias chain`() {
        doTest(
            """
            deftype Foo = int;
            deftype Bar = Foo;
            class C {
                Bar x;
            }
            def D : C;
            defvar <caret>v = D.x;
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test deftype alias of list`() {
        doTest(
            """
            deftype Ints = list<int>;
            class C {
                Ints x;
            }
            def D : C;
            defvar <caret>v = D.x;
        """.trimIndent(), TableGenListType(TableGenIntType)
        )
    }

    // Every alias names the previous one. Following an alias is launched rather than called, making the length of the
    // chain a matter of the heap rather than the stack.
    fun `test deep chain of type aliases does not overflow the stack`() {
        val depth = 500
        val type = typeAtCaret(buildString {
            appendLine("deftype T0 = int;")
            for (i in 1..depth) appendLine("deftype T$i = T${i - 1};")
            appendLine("class C {")
            appendLine("    T$depth x;")
            appendLine("}")
            appendLine("def D : C;")
            appendLine("defvar <caret>v = D.x;")
        }.trim(), onSmallStack = true)
        assertEquals(TableGenIntType, type)
    }

    fun `test deep chain of type aliases within lists does not overflow the stack`() {
        val depth = 500
        val type = typeAtCaret(buildString {
            appendLine("deftype T0 = int;")
            for (i in 1..depth) appendLine("deftype T$i = list<T${i - 1}>;")
            appendLine("class C {")
            appendLine("    T$depth x;")
            appendLine("}")
            appendLine("def D : C;")
            appendLine("defvar <caret>v = D.x;")
        }.trim(), onSmallStack = true)
        assertEquals((1..depth).fold<_, TableGenType>(TableGenIntType) { type, _ -> TableGenListType(type) }, type)
    }

    /**
     * Returns the type of the 'defvar' at the caret within [source], computed on a small stack if [onSmallStack], see
     * [computeOnSmallStack].
     */
    private fun typeAtCaret(source: String, onSmallStack: Boolean = false): TableGenType? {
        myFixture.configureByText("test.td", source)
        val statement = requireNotNull(myFixture.elementAtCaret.parentOfType<TableGenDefvarStatement>(withSelf = true))
        val compute = { statement.valueNode?.typeBlocking(TableGenCompilationContext.activeFor(statement)) }
        return if (onSmallStack) computeOnSmallStack { checkNotNull(compute()) } else compute()
    }

    // Naming both a class and an alias is an error TableGen reports; the latest of them is assumed to be meant.
    fun `test deftype following a class of the same name`() {
        doTest(
            """
            class Foo;
            deftype Foo = int;
            class C {
                Foo x;
            }
            def D : C;
            defvar <caret>v = D.x;
        """.trimIndent(), TableGenIntType
        )
    }

    fun `test class following a deftype of the same name`() {
        doTestString(
            """
            deftype Foo = int;
            class Foo;
            class C {
                Foo x;
            }
            def D : C;
            defvar <caret>v = D.x;
        """.trimIndent(), "Foo"
        )
    }

    fun doTest(source: String, expectedType: TableGenType) {
        assertEquals(expectedType, typeAtCaret(source))
    }

    /**
     * Variant of [doTest] comparing the rendered type, for types such as record types which have no value equality.
     */
    fun doTestString(source: String, expectedType: String) {
        assertEquals(expectedType, typeAtCaret(source).toString())
    }
}
