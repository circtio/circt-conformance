FIRRTL version 7.0.0
circuit Arithmetic:
  public module Arithmetic:
    input a: UInt<5>
    input b: UInt<8>
    output sum: UInt<9> @[math.rb 7:1]
    output quotient: UInt<5>
    output shifted: UInt<5>
    output less: UInt<1>
    output signed_quotient: UInt<5>
    output remainder: UInt<5>
    node _circt_23 = bits(b, 4, 0)
    node _circt_32 = bits(b, 4, 0)
    connect sum, add(pad(a, 8), b) @[math.rb 7:1]
    connect quotient, bits(mux(orr(b), div(pad(a, 8), b), UInt<8>(0)), 4, 0)
    connect shifted, bits(dshr(pad(a, 8), b), 4, 0)
    connect less, lt(asSInt(a), asSInt(bits(b, 4, 0)))
    connect signed_quotient, mux(orr(_circt_23), bits(asUInt(div(asSInt(a), asSInt(_circt_23))), 4, 0), UInt<5>(0))
    connect remainder, mux(orr(_circt_32), asUInt(rem(asSInt(a), asSInt(_circt_32))), UInt<5>(0))
