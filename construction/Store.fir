FIRRTL version 5.1.0
circuit Store:%[[{"class":"firrtl.transforms.DontTouchAnnotation","target":"~Store|Store>words"},{"class":"firrtl.AttributeAnnotation","target":"~Store|Store>words","description":"circt_rb_preset_v1_15_6d31"}]]
  public module Store:
    input clock: UInt<1>
    input we: UInt<1>
    input addr: UInt<3>
    input d: UInt<5>
    output q: UInt<5>
    reg words: UInt<5>[3], asClock(clock)
    wire _ram_data: UInt<5>
    connect q, _ram_data
    node _addr_valid = lt(addr, UInt<3>(3))
    connect _ram_data, mux(_addr_valid, words[mux(_addr_valid, bits(addr, 1, 0), UInt<2>(0))], UInt<5>(0))
    node _addr_valid_2 = lt(addr, UInt<3>(3))
    when and(_addr_valid_2, we):
      connect words[mux(_addr_valid_2, bits(addr, 1, 0), UInt<2>(0))], d
