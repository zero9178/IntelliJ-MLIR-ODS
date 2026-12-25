class Predicate<string condition> {
  string CondString = condition;
}

def HasAVX : Predicate</*<# condition = #>*/"Subtarget->hasAVX()">;
