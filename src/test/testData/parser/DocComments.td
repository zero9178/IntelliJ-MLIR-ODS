// Start of the file.
class A;

/// Multiple lines
/// and /* kinds */
/* of
   comments. */
class B; // Trailing.
class C;

// Detached.

// Attached.
def D {
  // Field.
  int x = 0; // Trailing.
  /* Same line. */ int y = 0;
  // Not documented.
  let x = 1;
  // Local defvars are not documented.
  defvar z = 1;
  // End of body.
}

#ifdef NO // Directive.
// Skipped.
class E;
#endif // Directive.
// After directive.
multiclass F {
  // Within multiclass.
  def _a;
}

// In front of directive.
#define G
class H;

foreach
  // Iterators are not documented.
  i = [1] in
  def I#i;

if true then
  // Multiple lines
  // within then.
  def J;
else
  // Within else.
  def K;

// region Not documentation.
// Within region.
class L;
// endregion
class M;// Trailing without a space.
class N;

// Defvar.
defvar o = 1;

defset list<A> p = {
  // Within defset.
  defvar q = 1;
}

if true then {
  // Local.
  defvar r = 1;
} else
  // Local without braces.
  defvar s = 1;

let x = 1 in
  defset list<A> t = {
    // Local despite the defset.
    defvar u = 1;
  }

// Not documented.
assert true, "";
// End of the file.
