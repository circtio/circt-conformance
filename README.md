# CIRCT conformance vectors

Each frontend implements a circuit independently and compares observed outputs
with the same inputs and expected results. The vectors are plain JSON and
do not require a library. See the [counter schema](https://github.com/circtio/circt-contracts/blob/main/schemas/counter.schema.json)
for the fields and numeric bounds.

## Test this checkout

Run `node --test test/counter.test.mjs` with Node.js 22. This checks every
value after reset, including wraparound, without a compiler or other checkout.

## Exercise individual frontends

Run these checks from a recursive [circt-workspace](https://github.com/circtio/circt-workspace/tree/main)
checkout with the pinned CIRCT tools on PATH, the Ruby bundle installed and
the native interpreter built.

```sh
(cd packages/circt-js-examples && npm ci --ignore-scripts && npm run test:conformance)
bundle exec ruby packages/circt-rb/test/conformance.rb
bundle exec ruby packages/circt-runtime/test/conformance.rb
```

The JavaScript test runs its emitted MLIR through Arcilator. The Ruby
check compares the dependency-free reference simulator with the native
interpreter. The Rust frontend check uses the native interpreter.
Add `--all` to the Rust command to include the JIT and ahead-of-time compiler.

## Check the packaged frontends together

Run `bundle exec rake packages:matrix` from the integration workspace root
when changing a package boundary or updating the vectors. The task builds the
Ruby SDK into a fresh gem home, packs `@circt/core` locally and builds the
Rust example against a local crate archive. The JavaScript and Rust programs
produce MLIR bytecode. The Ruby frontend elaborates its own counter through
FIRRTL. A fourth implementation reads a separate FIRRTL counter with a
native clock and synchronous reset.

All four designs run on the Rust interpreter, JIT, native compiler,
Arcilator and Verilator through the same session API. The test checks the
low and high clock phases against the [Ruby reference](https://github.com/circtio/circt-rb/blob/main/test/counter_vectors.rb)
and the expected values in the shared vectors. The two widths currently
exercise 40 combinations and 520 pin updates. Use the individual checks
above for a faster test of one frontend.

## Synchronous counter

[counter.json](counter.json) uses format `circt.conformance.counter.v1`.
Every case starts a fresh unsigned counter with `bits` bits. Assert the
active-high synchronous `reset` input for one rising `clock` edge to set
`count` to zero. Deassert reset, then increment modulo 2 raised to `bits`
on each rising edge. After settling, read `count` and compare it with the
next entry of `counts`. The initial reset edge has no corresponding entry.

The two-bit case crosses zero. The five-bit case must progress past three.
The pair catches both missing truncation and a hard-coded two-bit width.
Each count is an unsigned integer represented exactly by JavaScript numbers.
Add a new format identifier before changing the timing or numeric encoding.

## Native construction

[construction.json](construction.json) defines `circt.conformance.construction.v1`.
Every case supplies the language-neutral `build` request, the expected source
labels and latch names, and a sequence of pin values. The matching
[annotated FIRRTL files](construction/) are the exact replay inputs for
FIRRTL 7.0.0 and `firtool-1.162.0`. The Rust check compares the normalized typed
graph with both native request formats. The Ruby check runs the same vectors on
`circt-sim-ruby`, a fresh Ruby compilation, the current fixtures and the
[original FIRRTL 5.1 fixtures](construction/firrtl-5.1/).

| Top | Checked behavior |
| --- | --- |
| `Arithmetic` | Unsigned widening, large shifts, signed comparison, division and remainder, including a zero divisor |
| `Accumulate` | Active-low asynchronous reset, enable, hold and 5-bit wraparound |
| `Store` | A 3-word initialized RAM, out-of-range addresses and writes on rising edges |
| `Pair` | Hierarchy, vector ports, a specialized parameter and an omitted child input |

Each request indexes expressions within a module, starting at zero. An
expression can reference any earlier value. Literal and parameter values
are decimal strings so clients can represent wide bit patterns exactly.
`infix` checks the generator result width and inserts operand conversions.
`binary` uses explicitly sized operands and an explicit result width.
Every vector sets the listed input pins and checks the outputs after settling.
A `commit` of `true` samples a rising edge before checking the outputs.

[`specialization.json`](specialization.json) fixes the symbol names of a
hierarchy with two different leaf widths, a memory image and two parent
bindings. The typed Rust API and the Ruby bridge check these names before
running the construction cases. The fixture uses child-first indices so a
frontend can supply the generator tree before generating any operations.

The standalone oracle checks all 23 vectors using integer arithmetic and
explicit clock transitions. Run it from this repository.

```sh
ruby --disable-gems test/construction_oracle.rb
```

Run these additional checks from a recursive `circt-workspace` checkout.
The first runs the Ruby reference without any compiler. The second runs
the Rust typed API and batched requests against the same expected files.
The third requires the pinned compiler and Rust interpreter. It compiles
independent Ruby generators, compares native output with the exact FIRRTL,
and tests both circuits with the shared vectors.

```sh
ruby_bin="$(command -v ruby)"
RHDL_MINIMAL_RUNTIME=1 PATH=/nonexistent "$ruby_bin" --disable-gems -Ilib \
  packages/circt-conformance/test/construction.rb
cargo run --locked --manifest-path packages/circt-host/Cargo.toml \
  -p circt-builder --example conformance -- packages/circt-conformance
bundle exec ruby packages/circt-conformance/test/construction.rb
```

## ChiselSim reference circuits

The [typed adder](typed/adder.json) is a minimal v2 construction request.
It distinguishes the wrapping sum from the full sum and leaves both output
widths for inference. The [Scala sources](chisel) independently describe
the behavior of typed Ruby designs in the integration workspace. ChiselSim
runs the hardware under Verilator. The TSV traces preserve decimal integers
including signed results. Each row represents one settled observation.
For clocked circuits, the observation follows the rising edge unless
the trace has an explicit `edge` column. In `clocks`, 1 advances the
main clock, 2 advances the sample clock and 0 settles inputs without
advancing either clock.

| Trace | Checks |
| --- | --- |
| `arithmetic` | Signed wrapping and growing math, mixed products, minimum signed value, shifts and parity |
| `accumulate` | Register enable, priority of a later load, synchronous reset |
| `clocks` | Independent edges, interleaved sampling and asynchronous reset between edges |
| `records` | Nested bundles, MixedVec, Vec indexing, enum encodings and flipped handshakes |
| `storage` | Masked writes, asynchronous reads and defined old/new synchronous collisions |
| `utilities` | Population counts, encoders, reversal, bit patterns, dynamic bit updates, vector generation, fill and selection |
| `fifo`, `bypass`, `sram` | Round-robin grants and queue timing under stalls, flush, flow and pipe settings |
| `burst` | Conditional three-beat locks, explicit release, stalls, a valid pipeline, enabled shift register and a strided counter |

Run `chisel/reference --check` here with JDK 21, Coursier (`cs`), the
pinned `firtool-1.162.0`, make, a C++ compiler and Verilator. The script uses
Chisel 7.17.0, Scala 2.13.18 and its matching compiler plugin. It builds
in an empty temporary directory and compares every generated file. Use
`--write` only for an intentional reference change. Review the trace diff.

From a built integration workspace, run
`bundle exec ruby packages/circt-workspace/chisel.rb` to compare the
Ruby generators on the reference simulator, interpreter, JIT, native
compiler, Arcilator and Verilator. For a short check, prefix the command
with `BACKENDS=ruby` and pass the trace name as the final argument.
Consumers of the checked-in vectors need no Scala or Java installation.

### Upstream API inventory

[The inventory](chisel/surface.tsv) classifies the sources under `chisel3`,
`chiseltest` and `circt` in the 7.17.0 source JAR. The reference script
uses `sha256sum` and `unzip` to check the archive and its exact sorted file
list, including exclusions. A version change requires reviewing the scopes
and the integration workspace's capability matrix. These are source families.
A file count cannot establish behavioral equivalence.

* `-internal` covers private compiler implementation details.
* `-experimental` covers opt-in experimental packages and debug intrinsics.
  Public aliases such as ExtModule and the stable bit scans stay in scope.
* `-deprecated` covers the old BlackBox API and compatibility mixins.
* `-scala` covers Scala macros, ScalaTest adapters and the separate
  ChiselTest compatibility layer. ChiselSim behavior is in scope.

Each remaining key names a required capability in the workspace check.
The simulation oracle independently exercises the designs listed above.
The workspace checks additional features using hardware tests, the formal
solver and exported artifacts.
