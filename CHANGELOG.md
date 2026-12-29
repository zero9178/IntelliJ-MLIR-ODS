<!-- Keep a Changelog guide -> https://keepachangelog.com -->

# MLIR ODS Changelog

## [Unreleased]

### Fixed

- Adjacent string literals now evaluate to just the concatenation of the literals, as in TableGen. The whitespace and
  comments between them previously ended up in the value.

## [0.19.0] - 2026-12-26

### Added

- The settings page <kbd>Languages & Frameworks</kbd> > <kbd>TableGen</kbd> selects where the compilation commands of
  TableGen files are obtained from. By default, this is detected automatically, with CMake projects working as before.
- Projects opened in CLion from a compilation database use the `tablegen_compile_commands.yml` file next to their
  `compile_commands.json`.
- The path to a `tablegen_compile_commands.yml` file can be specified explicitly. This works in every IDE and for any
  build system.
- Pressing enter within a comment continues it. The text following the caret in a `//` or `///` comment is moved into a
  comment of the same kind, and in a block comment whose lines start with `*` the new line starts with one too.
- Pressing enter at the end of a `//` or `///` comment that documents a definition, i.e. is shown in its quick
  documentation, continues the comment on the new line.
- Pressing enter after the `/*` of an unclosed block comment on its own line adds the closing `*/`.
- Comments that document a definition, i.e. are shown in its quick documentation, are highlighted in the color of
  documentation comments. The color can be changed in the TableGen color settings.
- An unclosed block comment is reported as an error and, as in TableGen, extends to the end of the file.
- A gutter icon next to a class declaration, e.g. `class Pred;`, navigates to the definition of the class.
- Quick documentation of bang operators, also within completion, shows their signatures and description from the
  TableGen Programmer's Reference.
- TableGen files can be reformatted. This adjusts the spaces within a line and the indentation of statements. Statements
  spanning multiple lines keep their layout. The indent size can be configured under
  <kbd>Editor</kbd> > <kbd>Code Style</kbd> > <kbd>TableGen</kbd>.
- Inlay hints show the name of the template argument in front of each positional argument passed to a class or
  multiclass, e.g. `I<opcode = 0x88, format = MRMDestMem>`. Arguments that are references of the same name are left out,
  as are names of a single character, the arguments of classes and multiclasses with a single template argument and
  arguments preceded by a block comment, e.g. `/*isCommutable=*/`. Each of these can be included with an option.
  The hints are disabled by default and can be enabled under <kbd>Editor</kbd> > <kbd>Inlay Hints</kbd>.

### Changed

- Block comments nest, as in TableGen: a `/*` within a comment has to be closed as well before the comment ends.
- A macro defined by `#define` now applies to every `#ifdef` and `#ifndef` directive following it in the text of the
  compilation, as in TableGen: to those of the files included after it and to those of a file including the file
  defining it. A file is parsed again whenever the macros defined around it in its compilation context change.
- An `include` directive within a branch of `#ifdef`, `#ifndef` or `#else` that is not taken no longer makes the
  included file visible.
- Code within a branch of `#ifdef`, `#ifndef` or `#else` that is not taken now keeps its syntax highlighting and is
  faded, as in C++ files in CLion. This includes the comments at the start and end of the branch.
- Comments preceding a `defvar` that is local to a scope, e.g. the body of a class, are no longer shown in its quick
  documentation. These usually explain the implementation.

### Fixed

- Analysis no longer slows down drastically for values computed through long chains of classes or of other values.
- Named arguments of a multiclass passed in a `defm` or the parent list of a `multiclass` now refer to the template
  arguments they assign to, like the named arguments of a class.
- Accessing a field of a record taken from a field of a `def` whose value cannot be evaluated, e.g. as it refers to a
  `def` with a computed name, is no longer reported as an error if only a class deriving from the declared type of the
  field has the accessed field. This affected e.g. `foreach` iterators over such fields.
- The name of a `def` or `defm` and the right operand of `#`, unless it concatenates lists, no longer refer to global
  definitions of the same name. As in TableGen, these only refer to local variables, e.g. template arguments, and
  otherwise stand for themselves. This affects navigation, find usages, renaming and completion.

## [0.18.0] - 2026-12-08

### Added

- A `let` in the body of a class or `def` assigning to a field that the record does not have at that point, be it
  because no such field exists or because it is only defined after the `let`, is reported as an error.
- A `let` in the body of a class or `def` whose value is of a type that cannot be assigned to the field is reported as
  an error.
- A `let append` or `let prepend` assigning to a bit range is reported as an error.
- The items of top-level `let` statements now refer to the fields they assign to, enabling navigation, find usages and
  renaming. As in TableGen, a `let` applies to all records within it, including those of a `defm` and included files.
- Quick documentation of a `defvar`, a `foreach` iterator and the variables of `!foreach`, `!foldl`, `!filter` and
  `!sort` shows their type, which is not written out at their definition.
- Inlay hints show the type of a `defvar`, a `foreach` iterator and the variables of `!foreach`, `!foldl`, `!filter`
  and `!sort` in front of their name, unless it is obvious from a literal or class instantiation they are defined as.

### Fixed

- Indexing no longer fails for files containing a preprocessor directive within a value or type, e.g. a `#define`
  between two concatenated string literals.
- A list or string field built up with `let append` or `let prepend` now evaluates to the concatenation of all its
  parts, as in TableGen. Only its last part was used before, so e.g. accessing the field of a `def` was typed by that
  part alone.
- A `{` following a value is always parsed as a bit access, as in TableGen. A `let` or `foreach` missing its `in`
  followed by braces, e.g. `let x = 1 { def X; }`, was previously silently accepted, and an `if` missing its `then`
  reported a missing `else` instead.
- A `}` at the top level closing nothing is reported as an error and skipped. All statements following it were
  previously left unparsed.

## [0.17.0] - 2026-10-19

### Added

- Typing `<` inserts the matching `>` and shows the parameter info of the class being instantiated, if any. Typing `>`
  in front of the inserted `>` steps over it, and deleting the `<` deletes it.
- Fields of a `def` defined in terms of each other, e.g. `int g = f; let f = g;`, are reported as an error.
- A class statement following a definition of the same class, be it in the same file or a file included before, is
  reported as an error. A quick fix navigates to the closest such definition.
- A multiclass statement following another definition of the same multiclass, be it in the same file or a file included
  before, is reported as an error. A quick fix navigates to the closest such definition.
- The names in the parent list of `defm` and `multiclass` statements now refer to multiclasses, enabling navigation,
  find usages and renaming of multiclasses. As in TableGen, a name only refers to a multiclass preceding it once all
  `include` directives are pasted in. The names of a `defm` refer to classes instead, starting with the first name
  after the first one that names a class. Names that refer to nothing are reported as an error.
- The parameter info popup now shows the template arguments of the multiclass or class a name in the parent list of a
  `defm` or `multiclass` statement refers to.
- The names in the parent list of `defm` and `multiclass` statements are now completed with the multiclasses visible
  from them and, where a name of a `defm` may refer to a class, the visible classes. Selecting one with template
  arguments inserts `<>` and shows its parameter info.
- The names within the definition shown by quick documentation are now links: clicking a parent class, the class of a
  type, the record a field is defined in or a name within a value shows the documentation of the element it refers to.
  Only names referring to elements that have documentation are linked.
- A class statement within a `multiclass`, `foreach` or `if` statement is reported as an error and no longer referred
  to by any class reference. As in TableGen, classes may only be defined at the top level or within `let` and `defset`
  statements.
- A multiclass without any statement in its body is reported as an error.

### Changed

- The plugin now requires 2026.2 or newer.
- Accessing a field of a `def` now has the type of the field's value rather than its declared type, as in TableGen
  itself. For example, if `def D` has a field `Foo f = Derived<>;`, then `D.f` is of type `Derived`, so its fields can be
  resolved and completed.

### Removed

- Support for `tblgen-lsp-server`. The server was only used as a second source of diagnostics next to the plugin's own
  analysis. The settings page under `Tools` -> `TableGen` and the prompt to build the `tblgen-lsp-server` target are
  gone with it, and the plugin no longer requires an IDE with language server support.

### Fixed

- Fields of a `def` defined in terms of each other, e.g. `int g = f; let f = g;`, no longer cause a stack overflow.
- References to classes and defs, as well as their completion, now respect the order of declarations the way TableGen
  does: a name only refers to what precedes it once all `include` directives are pasted in. A class or def declared
  further down in the file, or in a file that is only included after the reference, was previously resolved and
  suggested although TableGen rejects such code.
- A value typed with the forward declaration of a class is no longer reported as having the wrong type where the 
  definition of the class is expected. The same goes for a class declared in two files neither of which includes the
  other: the two declarations are one and the same class wherever both are pasted in.
- Identifier completion no longer suggests a `def` or `defvar` of an included file whose name is shadowed by a template
  argument, `defvar` or other declaration of an enclosing scope. Such a name can only refer to the shadowing
  declaration, which is now the only suggestion offered for it.
- Identifier completion suggests the declarations of the enclosing scopes while indexing is still in progress.
- The body of a multiclass statement must be enclosed in braces, as in TableGen. A single statement following it
  without braces, e.g. `multiclass M def X;`, was previously accepted as its body.
- Indexing no longer fails for files containing a preprocessor directive directly after a value, e.g. an `#endif`
  following the last element of a list.

## [0.16.0] - 2026-09-10

### Added

- Quick documentation (Ctrl+Q or hover) for `class`, `multiclass`, `def` and `defvar` statements as well as fields. It
  shows the element's syntax-highlighted definition together with the comment block written directly above the element,
  rendered as Markdown.
- Typing `!` now offers completion for every bang operator known to the plugin, inserting the parentheses of its argument list and, in the case of `!cast`, also the angle brackets of its type argument. Delimiters that have already been written are reused and, if left unclosed, completed to a balanced pair, and the Tab key moves the caret out of an inserted pair — for `!cast`, from the type argument into the parentheses and finally behind them.
- Completing a class or the `list` and `bits` types now also enters angled brackets that were already written but are still empty, and the Tab key moves the caret out of the brackets after the content has been written.
- Added an error for bang operators that are missing their mandatory `<type>` argument, such as `!cast(x)`, or that are given one although they do not take any, such as `!add<int>(1, 2)`.

### Fixed

- Files reachable from the compile commands are now indexed right after opening a project, rather than only once a module's content roots happened to change afterwards. Their classes, defs and other definitions were previously not found by references, completion or find usages until e.g. CMake reconfigured.
- Completing `list` or `bits` in front of already written angled brackets no longer inserts a second empty pair.
- Selecting a class, `list` or `bits` completion by typing `<` no longer types that `<` into the angled brackets inserted by the completion.
- Fixed an exception when an include points to a file that isn't a TableGen file.
- TableGen files are now recognized based on the IDE's filetype setting rather than by extension.
- Completion no longer pops up on its own while an integer literal is being written. Since TableGen identifiers may start with digits, typing e.g. `1` previously offered every identifier starting with that digit. The popup appears as soon as the text can no longer become an integer literal, and explicitly requesting completion still offers those identifiers.
- A `#ifdef`, `#ifndef`, `#define`, `#else` or `#endif` in the middle of a line is no longer highlighted as a
  preprocessor directive after the line has been edited.

## [0.15.0] - 2026-08-07

### Added

- Added an error for `include` directives whose path cannot be resolved to a file.
- Added an error for class references that do not resolve to any class.
- Reference-resolution errors are suppressed in files not reachable from any compile commands, where references cannot be resolved anyway.
- Added reference resolution for `#ifdef`/`#ifndef` directives to their corresponding `#define`, including navigation, renaming from either side, and find usages.
- The `!cast` and `!filter` operators are now highlighted as bang operators.
- Added an error for accesses to a field that the surrounding record neither defines nor inherits.
- Added an editor banner warning that a file's includes and references cannot be resolved when the file is not reachable from any file with compile commands.
- `multiclass` statements now introduce a scope, so that references within them resolve to the multiclass' template arguments and to statements declared inside it.
- Added an error for a template argument whose value is of a type that is not assignable to the argument's declared type.
- Exceptions originating from the plugin can now be reported to the plugin's vendor from the IDE's error dialog.

### Changed

- Massively improved performance when compile commands or the include graph changes.

### Fixed

- Binary literals such as `0b1010` are now `bits<n>` values with one bit per digit written rather than integers, making e.g. `{ 0b1010, 0b0101 }` a `bits<8>` rather than a `bits<2>`.
- Binary literals are no longer accepted where TableGen requires an integer, such as the width of a `bits<n>` type.
- Usages of a definition are now highlighted and found in every TableGen file, rather than only in those belonging to the same module as the definition.
- A class that is forward declared before being defined, as LLVM's `Instruction` is, is now recognized as one class rather than two. Records deriving from its definition are therefore no longer reported as having the wrong type where the declaration is used as a template argument type or base class.

## [0.14.0] - 2026-06-25

### Added

- Added errors for unknown bang operators and for bang operators given the wrong number of arguments
- Added an error for a `!div` whose divisor evaluates to a constant zero, including when the zero only becomes apparent through a `def`'s instantiation of a class
- Added support for the `!sort` operator
- Added support for the `!filter` operator, including reference resolution and type inference of its iteration variable
- Added support for the `!switch` operator, including validation of its case clauses and mandatory default value
- Added an inspection reporting fields that redefine an existing field, with a quick fix to convert them into a `let` statement
- Added an error for positional arguments that follow a named argument in a class argument list
- Added distinct syntax highlighting for named arguments in a class argument list
- Added reference resolution and renaming for named arguments in a class argument list
- Added errors for invalid class argument lists: duplicate arguments, unknown or excess arguments, and missing required arguments

## [0.13.0] - 2026-05-13

### Added

- Added a settings page under `Tools` -> `TableGen` that allows disabling the LSP.
- Added support for `append` and `prepend` modifiers in `let` items and statements

### Fixed

- The plugin is now compatible with all JetBrains IDEs.
- Auto-completion of directories in `include` will no longer place redundant slashes. 
- `let`-item syntax in `let`-statements has been to their new syntax with braces rather than angle-brackets.

## [0.12.0] - 2026-02-05

### Added

- Line markers for fields that are overwritten (either by `let` or another field).
- Breadcrumbs in the UI for TableGen elements that open a scope.
- Identifier resolution for `foreach` statements.

### Fixed

- Stale includes paths when `tablegen_compile_commands.yml` is modified, created or deleted.

## [0.11.0] - 2025-09-01

### Added

- Line markers to `let` body items that navigates to the previous `let` statement that is overridden.
- Line markers to `class` statements that allows navigation to derived `def`- and `class` statements.

### Fixed

- Class statement lookup used for fields now finds definitions before declarations.
- Exception when the user wrote infinite `include` statements.

## [0.10.0] - 2025-08-21

### Added

- Code completion for identifiers in included files.
- Brace insertion for click string literals. Typing `[{` will now automatically insert `}]`.
- Parameter info popup for class instantiation now shows the parameter name and type of the corresponding template arguments of the class.
- Implemented global `def` lookup. 

### Fixed

- Better error recovery for invalid syntax in `dag` arguments.
- Better error recovery for invalid syntax in `dag` init lists.
- Better error recovery for invalid syntax in inheritance list.
- Fixed an exception when an included file gets deleted.
- `include` statements included as part of the context (i.e. `test.td` file is only used as part of compilation of `other.td` and `other.td` has includes before `test.td`) are now properly tracked.

## [0.9.0] - 2025-07-22

### Added

- Trailing comma syntax for slice elements
- Parsing of `include` statements anywhere in the file
- Cross-file class name completion
- Parsing dump statements within records

### Fixed

- Stack overflow exception when using `Find Usage` on a TableGen file
- Syntax errors in slice syntax when using a `-` separator
- Exception when an include directory is deleted
- Correct parsing of `def` names to exclude curly braces
- Index-out-of-date exceptions and improved startup time
- Class name resolution within the referenced class
- Error recovery when parsing parent class lists

## [0.8.0] - 2025-07-12

### Added

- Support for remote CLion toolchains in include resolution
- Preprocessor support with conditional compilation and highlighting

### Fixed

- Find usage action no longer working
- Parser error recovery in list inits
- Parser error recovery in the top level file
- LSP build prompt is no longer shown for unsupported toolchains
- Fixed exception when include directory is deleted

## [0.7.0] - 2025-05-29

### Added

- Code completion for keywords
- Code completion for `let` targets in bodies
- Always inserting matching braces

### Fixed

- Compatibility with future IDE versions

## [0.6.0] - 2025-04-20

### Added

- Added usage type categories in `Find Usage`
- Local code completion of class types
- Local code completion of `def` values
- Code completion of field names
- Code completion of paths in `include` directives
- Added `def`s and `class`s to the GoTo menu (pressing shift twice)
- Resolve `def`s to `!foldl` and `!foreach` operators

### Fixed

- Fix null pointer exception on `defvar`s without a name
- Null pointer exception while typing `include` strings
- Parser recovery in class template definitions
- Compilation against 2025 IDE versions

### Removed

- Disabled use of LSP for `Find usage` and `Goto Definition`. The IDE is more accurate at this point and having two
items in the `Find usage` functionality confusing for users.

## [0.5.0] - 2025-03-23

### Added

- Added resolution of simple identifiers referring to `def`s and similar.
- Restrict `def` search to files which are included (directly or transitively) in the current file.
- Added resolution of class names to class statements.
- Added resolution of field names.
- Identifiers referencing fields are now highlighted as such.
- Implemented renaming of `def`s
- Implemented renaming of classes
- Implemented renaming of fields

### Fixed

- Fixed exception in highlighter when `let` does not yet have a field identifier.
- Parsing priority of the `#` operator

## [0.4.0] - 2025-02-18

### Added

- Added resolution of include statements, enabling the `GoTo` action 
- Implemented renaming of include statements, enabling the `Rename` action of TableGen files
- Implemented syntax highlighting of preprocessor directives and macro names

## [0.3.0] - 2025-02-04

### Added

- Syntax highlighting of fields in `let`-expressions, record fields and field accesses
- Color page in `Editor -> Color Scheme -> TableGen` 
- Added editor folding of code literals, braced bodies and angle brackets   
- Syntax highlighting of bang operators

## [0.2.0] - 2025-01-16

### Added

- Enabled `Comment with Line/Block Comment` functionality in TableGen
- Implemented automatic insertion of pairs of `"` (Smart Keys `Insert Pair Quote` functionality)
- Implement syntax highlighting of escape sequences in string literals

### Fixed

- Enable and verify for 2025 IDEs

## [0.1.0] - 2025-01-03

### Added

- Initial file type and syntax highlighting support
- Add highlighting of matching delimiters

## [0.0.2] - 2025-01-01

### Fixed

- Possible race conditions and cancellations on project startup leading to the LSP not being started.

## [0.0.1] - 2024-12-27

### Added

- Support for using `tblgen-lsp-server` built as part of the opened CMake project

[Unreleased]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.19.0...HEAD
[0.19.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.18.0...v0.19.0
[0.18.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.17.0...v0.18.0
[0.17.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.16.0...v0.17.0
[0.16.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.15.0...v0.16.0
[0.15.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.14.0...v0.15.0
[0.14.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.13.0...v0.14.0
[0.13.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.12.0...v0.13.0
[0.12.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.11.0...v0.12.0
[0.11.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.10.0...v0.11.0
[0.10.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.9.0...v0.10.0
[0.9.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.8.0...v0.9.0
[0.8.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.7.0...v0.8.0
[0.7.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.6.0...v0.7.0
[0.6.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.5.0...v0.6.0
[0.5.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.4.0...v0.5.0
[0.4.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.0.2...v0.1.0
[0.0.2]: https://github.com/zero9178/IntelliJ-MLIR-ODS/compare/v0.0.1...v0.0.2
[0.0.1]: https://github.com/zero9178/IntelliJ-MLIR-ODS/commits/v0.0.1
