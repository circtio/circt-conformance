FIRRTL version 7.0.0
circuit Accumulate: %[[{"class":"firrtl.transforms.DontTouchAnnotation","target":"~Accumulate|Accumulate>q_q"}]]
  public module Accumulate:
    input clock: UInt<1>
    input rst_n: UInt<1>
    input en: UInt<1>
    input d: UInt<5>
    output q: UInt<5>
    regreset q_q: UInt<5>, asClock(clock), asAsyncReset(not(rst_n)), UInt<5>(5) @[controls.rb 12:1]
    connect q, q_q
    connect q_q, mux(en, bits(add(q_q, d), 4, 0), q_q) @[controls.rb 12:1]
