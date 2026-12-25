class Inst<bits<8> opcode, string asmString, list<string> predicates> {
  bits<8> Opcode = opcode;
  string AsmString = asmString;
  list<string> Predicates = predicates;
}

defvar predicates = ["HasAVX"];
def MOV8mr : Inst</*<# opcode = #>*/0x88, /*<# asmString = #>*/"mov{b}", predicates>;
def MOV8rm : Inst</*<# opcode = #>*/0x8A, asmString = "mov{b}", predicates = []>;
