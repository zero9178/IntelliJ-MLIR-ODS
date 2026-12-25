package com.github.zero9178.mlirods

import com.github.zero9178.mlirods.model.IncludePaths
import com.intellij.testFramework.fixtures.BasePlatformTestCase

class TableGenReferenceAnnotatorTest : BasePlatformTestCase() {

    fun `test resolving include is not flagged`() {
        myFixture.addFileToProject("sub/target.td", "")
        val main = myFixture.configureByText(
            "test.td", """
            include "sub/target.td"
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(listOf(main.virtualFile.parent)))
        )
        myFixture.checkHighlighting()
    }

    fun `test include with a missing directory is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            include <error descr="Cannot resolve file 'missing/target.td'">"missing/target.td"</error>
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(listOf(main.virtualFile.parent)))
        )
        myFixture.checkHighlighting()
    }

    fun `test include with a missing file is flagged`() {
        myFixture.addFileToProject("sub/keep.td", "")
        val main = myFixture.configureByText(
            "test.td", """
            include <error descr="Cannot resolve file 'sub/missing.td'">"sub/missing.td"</error>
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(listOf(main.virtualFile.parent)))
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved include without a context is suppressed`() {
        // A file without an active context cannot resolve any include, so the annotator does not run there instead of
        // drowning the file in false positives.
        myFixture.configureByText(
            "test.td", """
            include "missing/target.td"
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved class is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            def D : <error descr="Cannot resolve class 'Missing'">Missing</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test resolved class is not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base;
            def D : Base;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved class without a context is suppressed`() {
        // Without a context, references cannot be resolved, so the annotator does not run there.
        myFixture.configureByText(
            "test.td", """
            def D : Missing;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved multiclass is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            defm d : <error descr="Cannot resolve multiclass 'Missing'">Missing</error>;
            multiclass N : <error descr="Cannot resolve multiclass 'Missing'">Missing</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test resolved multiclass and class are not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            multiclass M { def a; }
            class C;
            defm d : M, C;
            multiclass N : M;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test class deriving from itself is flagged`() {
        // TableGen crashes on either. A forward declaration is the same class as its definition.
        val main = myFixture.configureByText(
            "test.td", """
            class A<int a> : <error descr="Class 'A' cannot derive from itself">A</error><a> { int f = a; }
            class B;
            class B : <error descr="Class 'B' cannot derive from itself">B</error> { int g = 1; }
            def D : A<1>, B;
            defvar v = !add(D.f, D.g);
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved name of a defm is flagged as multiclass or class depending on its position`() {
        // The names of a 'defm' refer to classes starting with the first name after the first one that names a class.
        val main = myFixture.configureByText(
            "test.td", """
            multiclass M { def a; }
            class C;
            defm d : M, <error descr="Cannot resolve multiclass 'Missing'">Missing</error>, C, <error descr="Cannot resolve class 'Missing'">Missing</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test class as first name of a defm is flagged`() {
        // The first name of a 'defm' always refers to a multiclass.
        val main = myFixture.configureByText(
            "test.td", """
            class C;
            defm d : <error descr="Cannot resolve multiclass 'C'">C</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test multiclass following the reference is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            defm d : <error descr="Cannot resolve multiclass 'M'">M</error>;
            multiclass M { def a; }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test unresolved multiclass without a context is suppressed`() {
        // Without a context, references cannot be resolved, so the annotator does not run there.
        myFixture.configureByText(
            "test.td", """
            defm d : Missing;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test type alias is not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            deftype Foo = int;
            class C {
                Foo x;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test type alias used as a class is flagged`() {
        // Type aliases live in a namespace of their own, so only a type may name one.
        val main = myFixture.configureByText(
            "test.td", """
            deftype Foo = int;
            def D : <error descr="Cannot resolve class 'Foo'">Foo</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test access to a non-existent field is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base {
                int x = 0;
            }
            defvar v = Base<>.<error descr="Record 'Base' has no field named 'nope'">nope</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test access to an existing field is not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base {
                int x = 0;
            }
            defvar v = Base<>.x;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test access to an inherited field is not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base {
                int x = 0;
            }
            class Derived : Base;
            defvar v = Derived<>.x;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test access to a field of a def value that cannot be evaluated is not flagged`() {
        // The defs of 'PrimitiveType' have computed names that are not resolved. TableGen gives the values of the fields
        // of 'T' the type of the records they hold, which may derive from the declared type 'Type' and have 'kind'.
        val main = myFixture.configureByText(
            "test.td", """
            class Type;
            class PrimitiveType<string k> : Type {
              string kind = k;
            }
            foreach k = ["u", "s"] in
              def k # 16 : PrimitiveType<k>;
            def T {
              list<Type> Int16 = [s16, u16];
              Type First = s16;
            }
            foreach t = T.Int16 in
              def "x" # t.kind;
            defvar first = T.Int16[0].kind;
            defvar f = T.First.kind;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test access to a field of an undefined def value is flagged`() {
        // TableGen does not fold the field access of a '?' value, leaving it with the declared type of the field.
        val main = myFixture.configureByText(
            "test.td", """
            class Type;
            class PrimitiveType : Type {
              string kind = "s";
            }
            def T {
              Type t = ?;
            }
            defvar k = T.t.<error descr="Record 'Type' has no field named 'kind'">kind</error>;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test field access on an unresolved class is not double-flagged`() {
        // The unresolved class is already reported; the field access on it should stay quiet.
        val main = myFixture.configureByText(
            "test.td", """
            defvar v = <error descr="Cannot resolve class 'Missing'">Missing</error><>.nope;
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test unknown field without a context is suppressed`() {
        // Without a context, field resolution cannot run, so the annotator does not fire.
        myFixture.configureByText(
            "test.td", """
            class Base {
                int x = 0;
            }
            defvar v = Base<>.nope;
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }

    fun `test let assigning to a non-existent field is flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base {
                int x = 0;
            }
            def D : Base {
                let <error descr="Cannot resolve field 'nope'">nope</error> = 1;
                let <error descr="Cannot resolve field 'b'">b</error>{0} = 1;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test let assigning to a field defined after it is flagged`() {
        // TableGen applies the 'let' where it occurs, at which point the field does not exist yet.
        val main = myFixture.configureByText(
            "test.td", """
            class A {
                let <error descr="Cannot resolve field 'x'">x</error> = 1;
                int x = 0;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test let assigning to an existing or inherited field is not flagged`() {
        val main = myFixture.configureByText(
            "test.td", """
            class Base {
                list<int> l = [];
            }
            class Derived : Base {
                int x = 0;
                let x = 1;
            }
            def D : Derived {
                let x = 2;
                let append l = [1];
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test let in a record with an unresolved base class is not double-flagged`() {
        // The field may come from the unresolved class, which is already reported.
        val main = myFixture.configureByText(
            "test.td", """
            def D : <error descr="Cannot resolve class 'Missing'">Missing</error> {
                let x = 1;
            }
        """.trimIndent()
        )
        installCompileCommands(
            project, mapOf(main.virtualFile to IncludePaths(emptyList()))
        )
        myFixture.checkHighlighting()
    }

    fun `test let assigning to a non-existent field without a context is suppressed`() {
        // Without a context, field resolution cannot run, so the annotator does not fire.
        myFixture.configureByText(
            "test.td", """
            def D {
                let nope = 1;
            }
        """.trimIndent()
        )
        myFixture.checkHighlighting()
    }
}
