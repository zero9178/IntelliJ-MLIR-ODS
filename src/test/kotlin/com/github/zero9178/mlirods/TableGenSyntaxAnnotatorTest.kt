package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.IncludePaths
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TableGenSyntaxAnnotatorTest : BasePlatformTestCase() {

    fun `test unterminated block comment`() {
        myFixture.configureByText(
            "test.td", """
            def A;
            <error descr="Unterminated comment">/*</error> /* */
            def B;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test nested block comment`() {
        myFixture.configureByText(
            "test.td", """
            /* /* def A; */ def B; */
            def C;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test valid let mode`() {
        myFixture.configureByText(
            "test.td", """
            class F {
                list<int> i = [];
                let append i = [10];
                let prepend i = [10];
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test invalid let mode`() {
        myFixture.configureByText(
            "test.td", """
            class F {
                list<int> i = [];
                let <error descr="Expected one of 'append' or 'prepend' instead of 'apend'">apend</error> i = [10];
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test appending let to a bit range`() {
        myFixture.configureByText(
            "test.td", """
            class C {
                list<int> l = [];
                let append l<error descr="Cannot 'append' to a bit range">{0}</error> = [1];
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test top level prepending let to a bit range`() {
        myFixture.configureByText(
            "test.td", """
            class C { string s = ""; }
            let prepend s<error descr="Cannot 'prepend' to a bit range">{0, 1}</error> = "a" in
            def D : C;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test valid switch`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !switch(0, 1: "one", 2: "two", "default");
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test valid switch with single case`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !switch(0, 1: "one", "default");
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test switch missing default`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !switch(0, 1: "one", <error descr="'!switch' requires a default value as its last argument">2: "two"</error>);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test switch misplaced default`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !switch(0, <error descr="Only the last '!switch' argument may be the default; expected ':' followed by a value">"oops"</error>, 1: "one", "default");
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test switch multiple misplaced defaults`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !switch(0, <error descr="Only the last '!switch' argument may be the default; expected ':' followed by a value">1</error>, <error descr="Only the last '!switch' argument may be the default; expected ':' followed by a value">2</error>, 3: "three", "default");
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test switch missing case`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="'!switch' requires at least one 'case : value' pair">!switch(0, "default")</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test known bang operator`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !add(1, 2);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test unknown bang operator`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Unknown bang operator '!bogus'">!bogus</error>(1, 2);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test fixed arity operator with correct count`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !div(6, 2);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test division by zero`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !div(6, <error descr="Division by zero">0</error>);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test division by non-integer divisor is not flagged`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !div(6, "x");
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test division by zero through a defvar`() {
        doResolvingTest(
            """
            defvar z = 0;
            defvar v = !div(6, <error descr="Division by zero">z</error>);
        """.trimIndent()
        )
    }

    fun `test division by an unknown template argument is not flagged`() {
        doResolvingTest(
            """
            class C<int x> { int v = !div(6, x); }
        """.trimIndent()
        )
    }

    fun `test division by zero revealed through a def instantiation`() {
        doResolvingTest(
            """
            class C<int x> { int v = !div(6, x); }
            def <error descr="Division by zero">D</error> : C<0>;
        """.trimIndent()
        )
    }

    fun `test division by zero in a partial assignment to an undeclared field is revealed on instantiation`() {
        doResolvingTest(
            """
            class C<int x> { let append <error descr="Cannot resolve field 'l'">l</error> = [!div(6, x)]; }
            def <error descr="Division by zero">D</error> : C<0>;
        """.trimIndent()
        )
    }

    fun `test division by a non-zero template argument is not flagged`() {
        doResolvingTest(
            """
            class C<int x> { int v = !div(6, x); }
            def D : C<2>;
        """.trimIndent()
        )
    }

    fun `test fields defined in terms of each other`() {
        doResolvingTest(
            """
            def <error descr="Fields 'f', 'g' are defined in terms of each other">A</error> {
                int f = 0;
                int g = f;
                let f = g;
            }
        """.trimIndent()
        )
    }

    fun `test fields defined in terms of each other through a base class`() {
        doResolvingTest(
            """
            class C { int f = 0; int g = f; }
            def <error descr="Fields 'f', 'g' are defined in terms of each other">A</error> : C { let f = g; }
        """.trimIndent()
        )
    }

    fun `test field defined in terms of itself`() {
        doResolvingTest(
            """
            def <error descr="Field 'f' is defined in terms of itself">A</error> { int f = 0; let f = !add(f, 1); }
        """.trimIndent()
        )
    }

    fun `test field referring to a cycle is not reported`() {
        doResolvingTest(
            """
            def <error descr="Fields 'f', 'g' are defined in terms of each other">A</error> {
                int f = 0;
                int g = f;
                int h = f;
                let f = g;
            }
        """.trimIndent()
        )
    }

    fun `test self reference in an untaken if branch is not reported`() {
        doResolvingTest(
            """
            def A { int i = 0; let i = !if(1, 0, i); }
        """.trimIndent()
        )
    }

    fun `test fields defined in terms of each other in a class are not reported`() {
        doResolvingTest(
            """
            class C { int f = 0; int g = f; let f = g; }
        """.trimIndent()
        )
    }

    fun `test division by zero through an overridden field is revealed on instantiation`() {
        doResolvingTest(
            """
            class C { int x = 1; int v = !div(6, x); }
            def <error descr="Division by zero">D</error> : C { let x = 0; }
        """.trimIndent()
        )
    }

    fun `test division by zero literal inside a def is reported once`() {
        doResolvingTest(
            """
            def D { int v = !div(6, <error descr="Division by zero">0</error>); }
        """.trimIndent()
        )
    }

    fun `test constant division by zero is flagged even in a dead if branch`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !if(1, 0, !div(6, <error descr="Division by zero">0</error>));
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test division by zero in a live if branch is flagged`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !if(1, !div(6, <error descr="Division by zero">0</error>), 0);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test division by zero in a live if branch is revealed on instantiation`() {
        doResolvingTest(
            """
            class C<int x> { int v = !if(1, !div(6, x), 99); }
            def <error descr="Division by zero">D</error> : C<0>;
        """.trimIndent()
        )
    }

    fun `test division by zero in a dead if branch is not flagged on instantiation`() {
        doResolvingTest(
            """
            class C<int x> { int v = !if(0, !div(6, x), 99); }
            def D : C<0>;
        """.trimIndent()
        )
    }

    fun `test division by zero nested in a class instantiation argument is revealed on instantiation`() {
        doResolvingTest(
            """
            class Inner<int y>;
            class C<int x> { Inner v = Inner<!div(6, x)>; }
            def <error descr="Division by zero">D</error> : C<0>;
        """.trimIndent()
        )
    }

    fun `test fixed arity operator with too few arguments`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!div' expects exactly 2 arguments, but got 1">!div(6)</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test fixed arity operator with too many arguments`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!div' expects exactly 2 arguments, but got 3">!div(6, 2, 1)</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test unary operator reports singular argument`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!not' expects exactly 1 argument, but got 0">!not()</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test variadic operator with many arguments`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !add(1, 2, 3, 4);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test variadic operator with too few arguments`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!add' expects at least 2 arguments, but got 1">!add(1)</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test optional arity operator within range`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !substr("hello", 1, 3);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test optional arity operator out of range`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!substr' expects 2 to 3 arguments, but got 1">!substr("hello")</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test operator with required type argument`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !cast<string>(5);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test operator missing required type argument`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!cast' requires a '<type>' argument">!cast</error>(5);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test operator missing required type argument is reported alongside a wrong argument count`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Bang operator '!getdagarg' expects exactly 2 arguments, but got 1"><error descr="Bang operator '!getdagarg' requires a '<type>' argument">!getdagarg</error>(d)</error>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test operator with optional type argument`() {
        myFixture.configureByText(
            "test.td", """
            class C;
            defvar d = (C);
            defvar with = !getdagop<C>(d);
            defvar without = !getdagop(d);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test operator with disallowed type argument`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !add<error descr="Bang operator '!add' does not take a '<type>' argument"><int></error>(1, 2);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    /**
     * The angle brackets delimiting the type argument are the ones directly following the operator, not the ones
     * within the type itself.
     */
    fun `test disallowed type argument is flagged including a nested type`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = !size<error descr="Bang operator '!size' does not take a '<type>' argument"><list<int>></error>([]);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test unknown operator with a type argument is only reported as unknown`() {
        myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Unknown bang operator '!bogus'">!bogus</error><int>(1);
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test positional only arguments`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            defvar v = C<1, 2>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test named only arguments`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            defvar v = C<a = 1, b = 2>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test positional before named arguments`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            defvar v = C<1, b = 2>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test positional after named argument`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            defvar v = C<a = 1, <error descr="Positional argument is not allowed after a named argument">2</error>>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class ref positional before named arguments`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            def D : C<1, b = 2>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class ref positional after named argument`() {
        myFixture.configureByText(
            "test.td", """
            class C<int a, int b>;
            def D : C<a = 1, <error descr="Positional argument is not allowed after a named argument">2</error>>;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    /**
     * Highlighting test that additionally installs compile commands so that class references resolve.
     */
    private fun doResolvingTest(source: String) {
        val file = myFixture.configureByText("test.td", source)
        installCompileCommands(
            project, mapOf(
                file.virtualFile to IncludePaths(emptyList())
            )
        )
        myFixture.checkHighlighting()
    }

    fun `test multiclass with statement`() {
        myFixture.configureByText(
            "test.td", """
            multiclass M {
              defvar v = 0;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test empty multiclass`() {
        myFixture.configureByText(
            "test.td", """
            multiclass M <error descr="A multiclass must contain at least one statement">{
              // Nothing.
            }</error>
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class within let and defset`() {
        myFixture.configureByText(
            "test.td", """
            class B { int x; }
            let x = 1 in {
              class C : B;
            }
            defset list<B> S = {
              class D;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class within multiclass`() {
        myFixture.configureByText(
            "test.td", """
            class B { int x; }
            multiclass M {
              def X : B;
              let x = 1 in {
                <error descr="A class cannot be defined within a multiclass">class C</error> : B;
              }
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class within foreach within multiclass`() {
        myFixture.configureByText(
            "test.td", """
            multiclass M {
              foreach i = [0] in
                <error descr="A class cannot be defined within a multiclass">class C</error>;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class within foreach`() {
        myFixture.configureByText(
            "test.td", """
            foreach i = [0] in {
              <error descr="A class cannot be defined within a 'foreach' loop">class C</error>;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test class within if`() {
        myFixture.configureByText(
            "test.td", """
            if 1 then {
              def X;
            } else {
              <error descr="A class cannot be defined within an 'if' statement">class C</error>;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }
}
