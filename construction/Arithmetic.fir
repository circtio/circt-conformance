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
    node _circt_14 = bits(b, 4, 0)
    node _circt_15 = asSInt(a)
    node _circt_16 = asSInt(_circt_14)
    node _circt_18 = orr(_circt_14)
    connect sum, add(a, b) @[math.rb 7:1]
    connect quotient, mux(orr(b), div(a, b), UInt<5>(0))
    connect shifted, dshr(a, b)
    connect less, lt(_circt_15, _circt_16)
    connect signed_quotient, mux(_circt_18, bits(asUInt(div(_circt_15, _circt_16)), 4, 0), UInt<5>(0))
    connect remainder, mux(_circt_18, asUInt(rem(_circt_15, _circt_16)), UInt<5>(0))
