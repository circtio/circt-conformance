// Chisel source used only to create independent hardware traces.
import chisel3._
import chisel3.util._

object Action extends ChiselEnum {
  val idle = Value(0.U)
  val send = Value(3.U)
  val stop = Value(5.U)
}

class Payload extends Bundle {
  val mode = Action()
  val data = Vec(2, UInt(5.W))
  val side = MixedVec(Bool(), SInt(4.W))
}
class Relay extends RawModule {
  val rx = IO(Flipped(Decoupled(new Payload)))
  val tx = IO(Decoupled(new Payload))
  tx <> rx
}
class Routing extends RawModule {
  val mode = IO(Input(UInt(3.W)))
  val x = IO(Input(UInt(5.W)))
  val y = IO(Input(UInt(5.W)))
  val side = IO(Input(SInt(4.W)))
  val index = IO(Input(Bool()))
  val valid = IO(Input(Bool()))
  val ready = IO(Input(Bool()))
  val tag = IO(Output(UInt(3.W)))
  val word = IO(Output(UInt(18.W)))
  val lane = IO(Output(UInt(5.W)))
  val accept = IO(Output(Bool()))
  val first = Module(new Relay)
  val second = Module(new Relay)
  first.rx.bits.mode := Action.safe(mode)._1
  first.rx.bits.data := VecInit(x, y)
  first.rx.bits.side(0) := index
  first.rx.bits.side(1) := side
  first.rx.valid := valid
  second.rx <> first.tx
  second.tx.ready := ready
  word := second.tx.bits.asUInt
  lane := second.tx.bits.data(index)
  accept := first.rx.fire
  tag := Action.idle.asUInt
  switch(second.tx.bits.mode) {
    is(Action.idle) { tag := Action.stop.asUInt }
    is(Action.send) { tag := Action.send.asUInt }
  }
}

class Storage extends Module {
  val rd = IO(Input(UInt(3.W)))
  val wr = IO(Input(UInt(3.W)))
  val d = IO(Input(UInt(16.W)))
  val mask = IO(Input(UInt(2.W)))
  val en = IO(Input(Bool()))
  val we = IO(Input(Bool()))
  val oldData = IO(Output(UInt(16.W)))
  val newData = IO(Output(UInt(16.W)))
  val asyncData = IO(Output(UInt(16.W)))
  // A reusable one-entry configuration still sees the bus address.
  // Chisel truncates both read and write indices to the only lane.
  val oneWord = IO(Output(UInt(16.W)))
  val oneLane = IO(Output(UInt(16.W)))
  val single = Mem(1, UInt(16.W))
  val lane = WireDefault(VecInit(0.U(16.W)))
  when(we) { single.write(wr, d) }
  lane(wr) := d
  oneLane := lane(rd)
  oneWord := single(rd)
  val asyncBank = Mem(8, Vec(2, UInt(8.W)))
  val writeFirst = SyncReadMem(8, Vec(2, UInt(8.W)), SyncReadMem.WriteFirst)
  when(we) {
    asyncBank.write(wr, d.asTypeOf(Vec(2, UInt(8.W))), mask.asBools)
    writeFirst.write(wr, d.asTypeOf(Vec(2, UInt(8.W))), mask.asBools)
  }
  val valid = RegNext(en, false.B)
  asyncData := Mux(en, asyncBank(rd).asUInt, 0.U)
  oldData := Mux(valid, RegEnable(asyncBank(rd).asUInt, en), 0.U)
  newData := Mux(valid, writeFirst.read(rd, en).asUInt, 0.U)
}

class Buffered(val depth: Int, val flow: Boolean, val pipe: Boolean, val sync: Boolean) extends Module {
  val req = IO(Input(UInt(3.W)))
  val data = IO(Input(UInt(24.W)))
  val ready = IO(Input(Bool()))
  val flush = IO(Input(Bool()))
  val grant = IO(Output(UInt(3.W)))
  val chosen = IO(Output(UInt(2.W)))
  val count = IO(Output(UInt(3.W)))
  val valid = IO(Output(Bool()))
  val bits = IO(Output(UInt(8.W)))
  val arb = Module(new RRArbiter(UInt(8.W), 3, initLastGrant=true))
  for (i <- 0 until 3) {
    arb.io.in(i).valid := req(i)
    arb.io.in(i).bits := data(8*i+7, 8*i)
  }
  val q = Module(new Queue(UInt(8.W), depth, pipe=pipe, flow=flow, useSyncReadMem=sync, hasFlush=true))
  q.io.enq <> arb.io.out
  q.io.flush.get := flush
  q.io.deq.ready := ready
  grant := VecInit(arb.io.in.map(_.ready)).asUInt
  chosen := arb.io.chosen
  count := q.io.count
  valid := q.io.deq.valid
  bits := Mux(valid, q.io.deq.bits, 0.U)
}

class BinaryUtilities extends RawModule {
  val a = IO(Input(UInt(8.W)))
  val b = IO(Input(UInt(3.W)))
  val ones = IO(Output(UInt(4.W)))
  val binary = IO(Output(UInt(3.W)))
  val one = IO(Output(UInt(8.W)))
  val enc = IO(Output(UInt(8.W)))
  val reverse = IO(Output(UInt(8.W)))
  val fill = IO(Output(UInt(8.W)))
  val pattern = IO(Output(Bool()))
  val converted = IO(Output(UInt(8.W)))
  val selected = IO(Output(UInt(8.W)))
  val updated = IO(Output(UInt(8.W)))
  val progress = IO(Output(UInt(24.W)))
  val matrix = IO(Output(UInt(36.W)))
  val flags = IO(Output(UInt(4.W)))
  val x = a(5,0)
  updated := x.bitSet(b, a(1))
  progress := VecInit.iterate(x, 4)(_ + 2.U).asUInt
  matrix := VecInit.tabulate(2, 3) { (i,j) => x + (i*3+j).U }.asUInt
  flags := Cat(PopCount.atLeast(2, x), PopCount.greaterThan(3, x),
    PopCount.equalTo(4, x), a(1).implies(x(0)))
  ones := PopCount(a)
  binary := Mux(a.orR, PriorityEncoder(a), 0.U)
  one := UIntToOH(b, 8)
  enc := PriorityEncoderOH(a)
  reverse := Reverse(a)
  fill := Fill(4, a(1,0))
  pattern := BitPat("b0??1?0?1") === a
  converted := BinaryToGray(a)
  selected := MuxLookup(b, a)(Seq(0.U -> 42.U, 6.U -> 0.U, 7.U -> 99.U))
}

// Exercise retained grants across idle cycles and stalls, then compare the
// differently gated latency of Pipe and ShiftRegister on accepted beats.
class BurstControl extends Module {
  val req = IO(Input(UInt(3.W)))
  val data = IO(Input(UInt(24.W)))
  val ready = IO(Input(Bool()))
  val releaseMask = IO(Input(UInt(3.W)))
  val grant = IO(Output(UInt(3.W)))
  val chosen = IO(Output(UInt(2.W)))
  val live = IO(Output(Bool()))
  val stickyGrant = IO(Output(UInt(3.W)))
  val stickyChosen = IO(Output(UInt(2.W)))
  val stickyLive = IO(Output(Bool()))
  val passed = IO(Output(Bool()))
  val payload = IO(Output(UInt(8.W)))
  val history = IO(Output(UInt(8.W)))
  val index = IO(Output(UInt(4.W)))
  val wrap = IO(Output(Bool()))

  val beats = Module(new LockingRRArbiter(UInt(8.W), 3, 3, Some((b: UInt) => b(7)), initLastGrant = true))
  val sticky = Module(new LockUntilReleaseRRArbiter(UInt(8.W), 3))
  for (i <- 0 until 3) {
    beats.io.in(i).valid := req(i)
    beats.io.in(i).bits := data(8*i+7, 8*i)
    sticky.io.in(i).valid := req(i)
    sticky.io.in(i).bits := data(8*i+7, 8*i)
    sticky.io.release(i) := releaseMask(i)
  }
  beats.io.out.ready := ready
  sticky.io.out.ready := ready
  grant := VecInit(beats.io.in.map(_.ready)).asUInt
  chosen := beats.io.chosen
  live := beats.io.out.valid
  stickyGrant := VecInit(sticky.io.in.map(_.ready)).asUInt
  stickyChosen := sticky.io.chosen
  stickyLive := sticky.io.out.valid
  val delayed = Pipe(beats.io.out.fire, beats.io.out.bits, 2)
  passed := delayed.valid
  payload := Mux(delayed.valid, delayed.bits, 0.U)
  history := ShiftRegister(sticky.io.out.bits, 3, 0.U(8.W), sticky.io.out.fire)
  val (offset, last) = Counter(2 until 14 by 3, enable = beats.io.out.fire)
  index := offset
  wrap := last
}

/** The two clocks never rise together. Settle-only rows check that a
  * pulse on clear takes effect even when the sample clock stands still.
  */
class ClockTransfer extends Module {
  val sampleClock = IO(Input(Clock()))
  val clear = IO(Input(Bool()))
  val enable = IO(Input(Bool()))
  val data = IO(Input(UInt(8.W)))
  val source = IO(Output(UInt(8.W)))
  val captured = IO(Output(UInt(8.W)))
  val delayed = IO(Output(UInt(8.W)))

  source := RegEnable(data, 33.U(8.W), enable)
  captured := withClockAndReset(sampleClock, clear.asAsyncReset) {
    RegNext(source, 165.U(8.W))
  }
  delayed := RegNext(captured, 42.U(8.W))
}
