FIRRTL version 7.0.0
circuit Store: %[[{"class":"firrtl.transforms.DontTouchAnnotation","target":"~Store|Store>words"},{"class":"firrtl.AttributeAnnotation","target":"~Store|Store>words","description":"circt_rb_preset_v1_15_6d31"}]]
  public module Store:
    input clock: UInt<1>
    input we: UInt<1>
    input addr: UInt<3>
    input d: UInt<5>
    output q: UInt<5>
    wire _ram_data: UInt<5>
    reg words: UInt<5>[3], asClock(clock)
    node _circt_10 = lt(addr, UInt<3>(3))
    node _circt_12 = mux(_circt_10, bits(addr, 1, 0), UInt<2>(0))
    node _circt_18 = lt(addr, UInt<3>(3))
    node _circt_20 = mux(_circt_18, bits(addr, 1, 0), UInt<2>(0))
    connect q, _ram_data
    connect _ram_data, mux(_circt_10, words[_circt_12], UInt<5>(0))
    when and(_circt_18, we):
      connect words[_circt_20], d
