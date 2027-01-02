FIRRTL version 7.0.0
circuit Store: %[[{"class":"firrtl.transforms.DontTouchAnnotation","target":"~Store|Store>words"},{"class":"firrtl.AttributeAnnotation","target":"~Store|Store>words","description":"circt_rb_preset_v1_15_6d31"}]]
  public module Store:
    input clock: UInt<1>
    input we: UInt<1>
    input addr: UInt<3>
    input d: UInt<5>
    output q: UInt<5>
    node _circt_5 = asClock(clock)
    node _circt_8 = lt(addr, UInt<3>(3))
    node _circt_11 = mux(_circt_8, bits(addr, 1, 0), UInt<2>(0))
    wire _circt_12: UInt<5>
    reg words: UInt<5>[3], _circt_5
    when and(_circt_8, we):
      connect words[_circt_11], d
    connect _circt_12, words[_circt_11]
    connect q, mux(_circt_8, _circt_12, UInt<5>(0))
