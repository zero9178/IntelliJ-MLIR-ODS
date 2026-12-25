class Encoding<bits<8> o, bit w> {
  bits<8> Opcode = o;
  bit HasREXW = w;
}

def MOV64mr : Encoding</*<# o = #>*/0x89, /*<# w = #>*/1>;
