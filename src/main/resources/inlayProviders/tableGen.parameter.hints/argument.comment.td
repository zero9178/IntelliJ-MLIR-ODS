class Inst<bits<8> opcode, bit isCommutable> {
  bits<8> Opcode = opcode;
  bit IsCommutable = isCommutable;
}

def ADD8rr : Inst</*<# opcode = #>*/0x00, /*isCommutable=*//*<# isCommutable = #>*/1>;
