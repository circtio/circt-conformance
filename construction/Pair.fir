FIRRTL version 7.0.0
circuit Pair: %[[{"class":"firrtl.AttributeAnnotation","target":"~Pair|Mix","description":"circt_rb_param_v1_3_5_mask"}]]
  public module Mix:
    input pair: UInt<4>[2]
    input key: UInt<4>
    output result: UInt<4>
    connect result, bits(xor(add(pair[0], pair[1]), pad(key, 5)), 3, 0)

  public module Pair:
    input x: UInt<4>
    input y: UInt<4>
    output q: UInt<4>
    inst mix of Mix
    connect mix.pair[0], x
    connect mix.pair[1], y
    connect mix.key, UInt<4>(5)
    connect q, mix.result
