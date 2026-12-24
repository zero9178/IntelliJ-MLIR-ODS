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
  // Defvar.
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

// Not documented.
assert true, "";
// End of the file.
