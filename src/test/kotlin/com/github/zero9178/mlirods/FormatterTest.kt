package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.language.TableGenLanguage
import com.intellij.application.options.CodeStyle
import com.intellij.openapi.actionSystem.IdeActions
import com.intellij.testFramework.fixtures.BasePlatformTestCase
import org.intellij.lang.annotations.Language

class FormatterTest : BasePlatformTestCase() {
    fun `test spacing`() = doFormat(
        $$"""
        def ins;
        class A<int a,int b=0 >{
          list < int > x=[ a,b] ;
          int y = !add (a , b);
          dag d = ( ins 1 : $var );
        }
        def x : A<a=1,b = 2>;
        """,
        $$"""
        def ins;
        class A<int a, int b = 0> {
          list<int> x = [a, b];
          int y = !add(a, b);
          dag d = (ins 1:$var);
        }
        def x : A<a = 1, b = 2>;
        """,
    )

    fun `test parent class lists`() = doFormat(
        """
        class A;
        class B   :A;
        def x      : A;
        def longer :   A;
        def y: A;
        def    : A;
        multiclass M { def a; }
        multiclass N   :M;
        defm z   :M;
        """,
        """
        class A;
        class B : A;
        def x : A;
        def longer : A;
        def y : A;
        def : A;
        multiclass M { def a; }
        multiclass N : M;
        defm z : M;
        """,
    )

    fun `test cond and switch clauses`() = doFormat(
        """
        defvar a = 1;
        defvar x = !cond(!eq(a, 1)   : 1,
                         !eq(a, 100) :2,
                         true:3);
        defvar y = !switch(a, 1 : "one", 2:"two", "many");
        """,
        """
        defvar a = 1;
        defvar x = !cond(!eq(a, 1): 1,
                         !eq(a, 100): 2,
                         true: 3);
        defvar y = !switch(a, 1: "one", 2: "two", "many");
        """,
    )

    fun `test bits`() = doFormat(
        """
        class A {
          bits<4> x = { 0, 1, 0, 1 };
          bits<2> y = x{ 1 - 0 };
          list<int> z = [0,1];
        }
        """,
        """
        class A {
          bits<4> x = {0, 1, 0, 1};
          bits<2> y = x{1-0};
          list<int> z = [0, 1];
        }
        """,
    )

    fun `test ranges`() = doFormat(
        """
        class A {
          bits<4> x = {0, 1, 0, 1};
          bits<2> y = x{ 3 -2 };
          bits<3> z = x{3 ... 2 , 0};
          list<int> l = [1, 2, 3];
          list<int> m = l[ 0 - 1 ];
          list<int> n = l[0 ... 1];
          int o = -1;
        }
        foreach i = { 0 - 3 } in
        def a#i : A {
          let x{ 1 - 0 } = {0, 1};
        }
        """,
        """
        class A {
          bits<4> x = {0, 1, 0, 1};
          bits<2> y = x{3-2};
          bits<3> z = x{3...2, 0};
          list<int> l = [1, 2, 3];
          list<int> m = l[0-1];
          list<int> n = l[0...1];
          int o = -1;
        }
        foreach i = {0-3} in
          def a # i : A {
            let x{1-0} = {0, 1};
          }
        """,
    )

    fun `test range ending in a hex literal stays valid`() = doFormat(
        """
        class A {
          bits<4> x = {0, 1, 0, 1};
          bits<2> y = x{ 1 - 0x0 };
          bits<2> z = x{1 ... 0x0};
        }
        """,
        """
        class A {
          bits<4> x = {0, 1, 0, 1};
          bits<2> y = x{1 - 0x0};
          bits<2> z = x{1...0x0};
        }
        """,
    )

    fun `test bodies`() = doFormat(
        """
        class A {
        int a;
              int b = 0;
            }
        multiclass M {
        def x : A;
        foreach i = [0, 1] in {
        def y#i : A;
        }
        if true then {
        def z : A;
        } else {
        def w : A;
        }
        }
        """,
        """
        class A {
          int a;
          int b = 0;
        }
        multiclass M {
          def x : A;
          foreach i = [0, 1] in {
            def y # i : A;
          }
          if true then {
            def z : A;
          } else {
            def w : A;
          }
        }
        """,
    )

    fun `test only nested let bodies are indented`() = doFormat(
        """
        class A { int a; }
        let a = 1 in {
          def x : A;
        }
        multiclass M {
        let a = 1 in {
        def y : A;
        }
        }
        """,
        """
        class A { int a; }
        let a = 1 in {
        def x : A;
        }
        multiclass M {
          let a = 1 in {
            def y : A;
          }
        }
        """,
    )

    fun `test let without braces`() = doFormat(
        """
        class A { int a; }
          let a = 1 in
        def x : A;
        multiclass M {
        let a = 1 in
        def y : A;
        }
        """,
        """
        class A { int a; }
        let a = 1 in
        def x : A;
        multiclass M {
          let a = 1 in
          def y : A;
        }
        """,
    )

    fun `test the lines of block comments are moved along`() = doFormat(
        """
        class A {
                /* A block comment
                 * continued
                 */
          int x;
        }
        """,
        """
        class A {
          /* A block comment
           * continued
           */
          int x;
        }
        """,
    )

    fun `test comments`() = doFormat(
        """
        class A {
        // Comment.
          int a;
              /* Comment. */
        }
//      int b;
        """,
        """
        class A {
          // Comment.
          int a;
          /* Comment. */
        }
        //      int b;
        """,
    )

    fun `test documentation is indented like what it documents`() = doFormat(
        """
        // Documentation
          // of A.
            class A<int a, int b> {
             // Documentation of x.
              int x = !add(a,
                           b);
        }
        multiclass M<bit c> {
          if c then
            // Documentation of y.
              def y : A<1,
                        2>;
        }
        """,
        """
        // Documentation
        // of A.
        class A<int a, int b> {
          // Documentation of x.
          int x = !add(a,
                       b);
        }
        multiclass M<bit c> {
          if c then
            // Documentation of y.
            def y : A<1,
                      2>;
        }
        """,
    )

    fun `test documentation in the first column does not affect what it documents`() = doFormat(
        """
        class A {
        //  int a;
              int b;
        }
        """,
        """
        class A {
        //  int a;
          int b;
        }
        """,
    )

    fun `test lines within code blocks are not moved`() = doFormat(
        """
        class A<code c>;
            def x : A<
              [{
                foo();
              }]>;
        """,
        """
        class A<code c>;
        def x : A<
          [{
                foo();
              }]>;
        """,
    )

    fun `test disabled code is not changed`() = doFormat(
        """
        #ifdef FOO
            def   x;
        #endif
          def y ;
        """,
        """
        #ifdef FOO
            def   x;
        #endif
        def y;
        """,
    )

    fun `test only the selection is formatted`() = doFormat(
        """
        class A {
              int a;
        <selection>      int b=1 ;</selection>
              int c;
        }
        """,
        """
        class A {
              int a;
          int b = 1;
              int c;
        }
        """,
    )

    fun `test enter in empty body`() = doEnter(
        """
        class A {<caret>}
        """,
        """
        class A {
          <caret>
        }
        """,
    )

    fun `test enter after statement in body`() = doEnter(
        """
        class A {
          int a;<caret>
        }
        """,
        """
        class A {
          int a;
          <caret>
        }
        """,
    )

    fun `test enter in the body of a top level let`() = doEnter(
        """
        class A { int a; }
        let a = 1 in {
        def x : A;<caret>
        }
        """,
        """
        class A { int a; }
        let a = 1 in {
        def x : A;
        <caret>
        }
        """,
    )

    fun `test enter after statement following let without braces`() = doEnter(
        """
        class A { int a; }
        multiclass M {
          let a = 1 in
          def x : A;<caret>
        }
        """,
        """
        class A { int a; }
        multiclass M {
          let a = 1 in
          def x : A;
          <caret>
        }
        """,
    )

    fun `test enter after in`() = doEnter(
        """
        class A { int a; }
        let a = 1 in<caret>
        def x : A;
        """,
        """
        class A { int a; }
        let a = 1 in
        <caret>
        def x : A;
        """,
    )

    fun `test enter after else`() = doEnter(
        """
        if true then
          def x;
        else<caret>
        """,
        """
        if true then
          def x;
        else
          <caret>
        """,
    )

    fun `test list of bits does not become a code block`() = doFormat(
        "defvar x = [ {0, 1}];",
        "defvar x = [ {0, 1}];",
    )

    // TODO: The '1;' following 'int e =' only records the current behaviour, which follows from continuation lines
    //       keeping their layout. It is not the intended final behaviour: It should be indented within its statement.
    fun `test lines continuing a statement keep their layout`() = doFormat(
        $$"""
        class A<int a,
                int b = 0>;
        class B<int a>;
        def ins;
          def x : A<1,
                    2>
              , B<
              3> {
              dag d = (ins 1:$a, // Comment.
                           // Comment.
                           2:$b
              );

              int e =
          1;
          }
        """,
        $$"""
        class A<int a,
                int b = 0>;
        class B<int a>;
        def ins;
        def x : A<1,
                  2>
            , B<
            3> {
          dag d = (ins 1:$a, // Comment.
                       // Comment.
                       2:$b
          );

          int e =
        1;
        }
        """,
    )

    // TODO: The braces following 'if true then' only record the current behaviour, which follows from continuation
    //       lines keeping their layout. It is not the intended final behaviour: They should line up with the 'if'.
    fun `test brace and else on their own line keep their layout`() = doFormat(
        """
          multiclass M
          {
          if true then
            {
            def x;
            }
          else
          def y;
          }
        """,
        """
        multiclass M
        {
          if true then
            {
              def x;
            }
          else
            def y;
        }
        """,
    )

    fun `test line breaks and blank lines are kept`() = doFormat(
        """
        class A { int a; int b;



          int c;

        }
        """,
        """
        class A { int a; int b;



          int c;

        }
        """,
    )

    fun `test long lines are not wrapped`() = doFormat(
        """
        defvar variable = !strconcat("a string which exceeds", "the margin", "together with the variable");
        """,
        """
        defvar variable = !strconcat("a string which exceeds", "the margin", "together with the variable");
        """,
    )

    fun `test indent size can be configured`() {
        // The fixture discards the settings after every test.
        CodeStyle.getSettings(project).getCommonSettings(TableGenLanguage.INSTANCE).indentOptions!!.INDENT_SIZE = 4
        doFormat(
            """
            class A {
              int a;
            }
            """,
            """
            class A {
                int a;
            }
            """,
        )
    }

    // TODO: This only records the current behaviour, which follows from continuation lines keeping their layout. It is
    //       not the intended final behaviour: Aligning with the first argument, for example, would be nicer.
    fun `test enter within a statement keeps the indent of the line`() = doEnter(
        """
        class A<int a, int b>;
        multiclass M {
          def x : A<1,<caret>2>;
        }
        """,
        """
        class A<int a, int b>;
        multiclass M {
          def x : A<1,
          <caret>2>;
        }
        """,
    )

    fun `test enter after a line continuing a statement keeps its indent`() = doEnter(
        """
        class A<int a, int b, int c>;
        def x : A<1,
                  2,<caret>
                  3>;
        """,
        """
        class A<int a, int b, int c>;
        def x : A<1,
                  2,
                  <caret>
                  3>;
        """,
    )

    private fun doFormat(@Language("TableGen") before: String, @Language("TableGen") after: String) {
        myFixture.configureByText("test.td", before.trimIndent())
        myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)
        myFixture.checkResult(after.trimIndent())
        // Formatting is stable.
        myFixture.performEditorAction(IdeActions.ACTION_EDITOR_REFORMAT)
        myFixture.checkResult(after.trimIndent())
    }

    private fun doEnter(@Language("TableGen") before: String, @Language("TableGen") after: String) {
        myFixture.configureByText("test.td", before.trimIndent())
        myFixture.type('\n')
        myFixture.checkResult(after.trimIndent())
    }
}
