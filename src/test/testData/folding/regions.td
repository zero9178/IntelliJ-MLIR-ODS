<fold text='Foo'>// region Foo

// Doc.
class A;
// endregion</fold>

class B;
class C <fold text='{...}'>{
  <fold text='Fields'>// region Fields

  int x = 0;
  // endregion</fold>

  int y = 0;
}</fold>
