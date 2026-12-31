// Independent Scala generators. All expected outputs below come from
// ChiselSim's Verilator process, never from a raised Ruby implementation.
import chisel3._
import chisel3.util._
import chisel3.simulator.ChiselSim
import java.nio.file.{Files, Paths}
import java.io.PrintWriter

class Arithmetic extends RawModule {
  val a = IO(Input(SInt(8.W)))
  val b = IO(Input(SInt(8.W)))
  val shift = IO(Input(UInt(3.W)))
  val wrap = IO(Output(SInt(8.W)))
  val full = IO(Output(SInt(9.W)))
  val difference = IO(Output(SInt(9.W)))
  val product = IO(Output(SInt(16.W)))
  val quotient = IO(Output(SInt(9.W)))
  val remainder = IO(Output(SInt(8.W)))
  val less = IO(Output(Bool()))
  val left = IO(Output(SInt(15.W)))
  val right = IO(Output(SInt(8.W)))
  val pair = IO(Output(UInt(16.W)))
  val parity = IO(Output(Bool()))
  val negated = IO(Output(SInt(8.W)))
  val magnitude = IO(Output(SInt(8.W)))
  val unsigned_neg = IO(Output(UInt(8.W)))
  val mixed = IO(Output(SInt(16.W)))
  val unsigned_zero = IO(Output(Bool()))
  val wrapped_diff = IO(Output(UInt(8.W)))
  val extended_diff = IO(Output(UInt(9.W)))
  wrap := a + b
  full := a +& b
  difference := a -& b
  product := a * b
  quotient := a / b
  remainder := a % b
  less := a < b
  left := a << shift
  right := a >> shift
  pair := Cat(a.asUInt, b.asUInt)
  parity := a.asUInt.xorR
  negated := -a
  magnitude := a.abs
  unsigned_neg := -b.asUInt
  mixed := b.asUInt * a
  unsigned_zero := !a.asUInt
  wrapped_diff := a.asUInt - b.asUInt
  extended_diff := a.asUInt -& b.asUInt
}

class Accumulate extends Module {
  val enable = IO(Input(Bool()))
  val load = IO(Input(Bool()))
  val data = IO(Input(UInt(8.W)))
  val total = IO(Output(UInt(8.W)))
  val r = RegInit(0.U(8.W))
  when(enable) { r := r + data }
  when(load) { r := data }
  total := r
}

object Reference extends App with ChiselSim {
  val chisel = Array("--firtool-binary-path", args(0))
  val options = Array("--mlir-disable-threading")
  val random = new scala.util.Random(717L)
  val out = Paths.get(args(1))
  def sample(xs: Bits*) = xs.map(_.peek().litValue)
  def flag(x: Boolean) = if (x) BigInt(1) else BigInt(0)
  def table(file: String, header: String)(test: (Seq[BigInt] => Unit) => Unit): Unit = {
    val stream = new PrintWriter(Files.newBufferedWriter(out.resolve(file + ".tsv")))
    try {
      stream.println(header.split(" ").mkString("\t"))
      test(row => stream.println(row.mkString("\t")))
    } finally stream.close()
  }
  table("arithmetic", "a b shift wrap full difference product quotient remainder less left right pair parity negated magnitude unsigned_neg mixed unsigned_zero wrapped_diff extended_diff") { write =>
    simulateRaw(new Arithmetic, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("arithmetic")) { dut =>
      val edges = Seq(-128, -127, -7, -1, 0, 1, 2, 63, 126, 127)
      val directed = for (a <- edges; b <- edges if b != 0) yield (a, b, math.abs(a + b) % 8)
      val many = Seq.fill(128)((random.nextInt(256) - 128, random.nextInt(256) - 128, random.nextInt(8)))
      for ((a, b, shift) <- directed ++ many if b != 0) {
        dut.a.poke(a.S)
        dut.b.poke(b.S)
        dut.shift.poke(shift.U)
        write(Seq[BigInt](a, b, shift) ++ Seq(dut.wrap, dut.full, dut.difference, dut.product,
          dut.quotient, dut.remainder, dut.less, dut.left, dut.right, dut.pair, dut.parity,
          dut.negated, dut.magnitude, dut.unsigned_neg, dut.mixed, dut.unsigned_zero,
          dut.wrapped_diff, dut.extended_diff).map(_.peek().litValue))
      }
    }
  }
  table("accumulate", "reset enable load data total") { write =>
    simulate(new Accumulate, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("accumulate")) { dut =>
      for (cycle <- 0 until 128) {
        val reset = cycle == 0 || cycle == 53
        val enable = random.nextBoolean()
        val load = cycle % 7 == 0
        val data = random.nextInt(256)
        dut.reset.poke(reset.B)
        dut.enable.poke(enable.B)
        dut.load.poke(load.B)
        dut.data.poke(data.U)
        dut.clock.step(1)
        write(Seq(reset.B.litValue, enable.B.litValue, load.B.litValue, data.U.litValue, dut.total.peek().litValue))
      }
    }
  }

  table("clocks", "edge reset clear enable data source captured delayed") { write =>
    simulate(new ClockTransfer, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("clocks")) { dut =>
      val rng = new scala.util.Random(336L)
      for (i <- 0 until 192) {
        val edge = Seq(1, 2, 1, 1, 2, 0, 0, 1, 2, 2, 1, 0)(i % 12)
        val reset = i == 0 || i == 31 || i == 78 || i == 79
        val clear = i == 0 || i % 24 == 5 || i == 82 || i == 92
        val enable = rng.nextBoolean()
        val data = rng.nextInt(256)
        dut.reset.poke(reset.B)
        dut.clear.poke(clear.B)
        dut.enable.poke(enable.B)
        dut.data.poke(data.U)
        if (edge == 1) dut.clock.step(1)
        if (edge == 2) dut.sampleClock.step(1)
        write(Seq[BigInt](edge, flag(reset), flag(clear), flag(enable), data) ++
          sample(dut.source, dut.captured, dut.delayed))
      }
    }
  }
  table("records", "mode x y side index valid ready tag word lane accept") { write =>
    simulateRaw(new Routing, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("records")) { dut =>
      for (i <- 0 until 120) {
        val mode = Seq(0, 3, 5)(i%3)
        val x = random.nextInt(32)
        val y = random.nextInt(32)
        val side = random.nextInt(16) - 8
        val index = i%2 == 0
        val valid = random.nextBoolean()
        val ready = random.nextBoolean()
        dut.mode.poke(mode.U)
        dut.x.poke(x.U)
        dut.y.poke(y.U)
        dut.side.poke(side.S)
        dut.index.poke(index.B)
        dut.valid.poke(valid.B)
        dut.ready.poke(ready.B)
        write(Seq[BigInt](mode, x, y, side, flag(index), flag(valid), flag(ready)) ++
          sample(dut.tag, dut.word, dut.lane, dut.accept))
      }
    }
  }
  table("storage", "reset rd wr d mask en we old_data new_data async_data one_lane one_word") { write =>
    simulate(new Storage, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("storage")) { dut =>
      for (i <- 0 until 144) {
        val rd = random.nextInt(8)
        val wr = if (i < 8) i else if (i%3 == 0) rd else random.nextInt(8)
        val d = random.nextInt(65536)
        val mask = if (i < 8) 3 else random.nextInt(4)
        val en = i >= 8 && i%7 != 0
        val we = i < 8 || random.nextBoolean()
        dut.reset.poke((i==0).B)
        dut.rd.poke(rd.U)
        dut.wr.poke(wr.U)
        dut.d.poke(d.U)
        dut.mask.poke(mask.U)
        dut.en.poke(en.B)
        dut.we.poke(we.B)
        dut.clock.step(1)
        write(Seq[BigInt](flag(i==0), rd, wr, d, mask, flag(en), flag(we)) ++
          sample(dut.oldData, dut.newData, dut.asyncData, dut.oneLane, dut.oneWord))
      }
    }
  }
  table("utilities", "a b ones binary one enc reverse fill pattern converted selected updated progress matrix flags") { write =>
    simulateRaw(new BinaryUtilities, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("utilities")) { dut =>
      for (a <- 0 until 256) {
        val b = random.nextInt(8)
        dut.a.poke(a.U)
        dut.b.poke(b.U)
        write(Seq[BigInt](a, b) ++ sample(dut.ones, dut.binary, dut.one, dut.enc,
          dut.reverse, dut.fill, dut.pattern, dut.converted, dut.selected,
          dut.updated, dut.progress, dut.matrix, dut.flags))
      }
    }
  }
  for ((name, depth, flow, pipe, sync) <- Seq(("fifo", 3, false, false, false),
    ("bypass", 1, true, true, false), ("sram", 4, true, false, true))) {
    table(name, "reset req data ready flush grant chosen count valid bits") { write =>
      simulate(new Buffered(depth, flow, pipe, sync), chiselOpts=chisel, firtoolOpts=options, subdirectory=Some(name)) { dut =>
        for (i <- 0 until 256) {
          val reset = i == 0 || i == 167
          val req = if (i < 25) 7 else random.nextInt(8)
          val data = random.nextInt(1 << 24)
          val ready = i%17 < 12 && random.nextBoolean()
          val flush = i%53 == 37
          dut.reset.poke(reset.B)
          dut.req.poke(req.U)
          dut.data.poke(data.U)
          dut.ready.poke(ready.B)
          dut.flush.poke(flush.B)
          dut.clock.step(1)
          write(Seq[BigInt](flag(reset), req, data, flag(ready), flag(flush)) ++
            sample(dut.grant, dut.chosen, dut.count, dut.valid, dut.bits))
        }
      }
    }
  }
  table("burst", "reset req data ready releaseMask grant chosen live stickyGrant stickyChosen stickyLive passed payload history index wrap") { write =>
    simulate(new BurstControl, chiselOpts=chisel, firtoolOpts=options, subdirectory=Some("burst")) { dut =>
      val rng = new scala.util.Random(913L)
      for (i <- 0 until 384) {
        val reset = i == 0 || i == 39 || i == 217
        val req = if (i < 18) 7 else if (i < 25) 0 else rng.nextInt(8)
        val data = if (i < 25) 0x9e8f80 + i else rng.nextInt(1 << 24)
        val ready = i % 11 < 8
        val release = if (i < 25) (if (i == 13) 7 else 0) else rng.nextInt(8)
        dut.reset.poke(reset.B)
        dut.req.poke(req.U)
        dut.data.poke(data.U)
        dut.ready.poke(ready.B)
        dut.releaseMask.poke(release.U)
        dut.clock.step(1)
        write(Seq[BigInt](flag(reset), req, data, flag(ready), release) ++
          sample(dut.grant, dut.chosen, dut.live, dut.stickyGrant, dut.stickyChosen,
                 dut.stickyLive, dut.passed, dut.payload, dut.history, dut.index, dut.wrap))
      }
    }
  }
}
