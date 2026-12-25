class Inst<bits<8> opcode, list<string> predicates> {
  bits<8> Opcode = opcode;
  list<string> Predicates = predicates;
}

defvar predicates = ["HasAVX"];
def MOV8mr : Inst</*<# opcode = #>*/0x88, /*<# predicates = #>*/predicates>;
