# frozen_string_literal: true

require 'json'
require 'circt/sim/ruby'

# Independent Ruby implementations. The reference path can run with an
# empty PATH, no gems and no access to the native compiler.
module Construction
  ROOT = File.expand_path('..', __dir__)

  class Arithmetic < CIRCT::Component
    input :a, width: 5
    input :b, width: 8
    output :sum, width: 9
    output :quotient, width: 5
    output :shifted, width: 5
    output :less
    output :signed_quotient, width: 5
    output :remainder, width: 5

    behavior do
      sum <= a + b
      quotient <= a / b
      shifted <= a >> b
      less <= a.slt(b)
      signed_quotient <= a.divs(b)
      remainder <= a.mods(b)
    end
  end

  class Accumulate < CIRCT::SequentialComponent
    include CIRCT::DSL::Behavior
    include CIRCT::DSL::Sequential
    input :clock
    input :rst_n
    input :en
    input :d, width: 5
    output :q, width: 5

    sequential clock: :clock, reset: :rst_n, reset_active_low: true, reset_values: { q: 5 } do
      q <= mux(en, q + d, q)
    end
  end

  class Store < CIRCT::Component
    include CIRCT::DSL::Memory
    input :clock
    input :we
    input :addr, width: 3
    input :d, width: 5
    output :q, width: 5

    memory :words, depth: 3, width: 5, initial: [17, 9, 27]
    async_read :q, from: :words, addr: :addr
    sync_write :words, clock: :clock, enable: :we, addr: :addr, data: :d
  end

  class Mix < CIRCT::Component
    parameter :mask, default: 0
    input_vec :pair, count: 2, width: 4
    input :key, width: 4, default: ->(_width, params) { params.fetch(:mask) }
    output :result, width: 4
    behavior { result <= (pair_0 + pair_1) ^ key }
  end

  class Pair < CIRCT::Component
    input :x, width: 4
    input :y, width: 4
    output :q, width: 4
    instance :mix, Mix, mask: 5
    port :x => [:mix, :pair_0]
    port :y => [:mix, :pair_1]
    port [:mix, :result] => :q
  end

  module_function

  def reference(component, vectors)
    ruby = component.new('reference')
    vectors.each_with_index do |vector, index|
      vector.fetch(:inputs).each { |pin, value| ruby.set_input(pin, value) }
      ruby.propagate
      vector.fetch(:outputs).each do |pin, expected|
        actual = ruby.get_output(pin)
        next if actual == expected

        raise "#{component} Ruby vector #{index} #{pin} expected #{expected}, got #{actual}"
      end
    end
  end

  def compiled(component, test)
    payload = test.fetch(:request)
    name = payload.fetch(:top)
    result = CIRCT::NativeCore.request('build', payload)
    raise "Wrong construction path for #{name}" unless result.fetch('construction') == 'circt.construction.v2'
    previous = File.read(File.join(ROOT, 'construction', 'firrtl-5.1', "#{name}.fir"))
    expected = File.read(File.join(ROOT, 'construction', "#{name}.fir"))
    raise "#{name} changed FIRRTL" unless result.fetch('firrtl') == expected
    raise "#{name} changed source files" unless result.fetch('files') == test.fetch(:files)
    raise "#{name} changed latches" unless result.fetch('latches') == test.fetch(:latches)

    generated = CIRCT.compile(component, frontend: :ruby, top: name, fresh: true)
    raise "Wrong construction path for #{component}" unless generated.provenance.fetch('construction') == result.fetch('construction')
    [generated, CIRCT.compile(expected, frontend: :firrtl), CIRCT.compile(previous, frontend: :firrtl)].each do |unit|
      CIRCT::Session.open(unit, backend: :interpreter) { |sim| CIRCT::Test.check(sim, test.fetch(:vectors)) }
    end
  end

  def run
    corpus = JSON.parse(File.read(File.join(ROOT, 'construction.json')), symbolize_names: true)
    raise 'Unknown corpus format' unless corpus.fetch(:format) == 'circt.conformance.construction.v1'
    unless RHDL.minimal_runtime?
      require 'circt/sim/rust'
      require 'circt/test'
      fixture = JSON.parse(File.read(File.join(ROOT, 'specialization.json')))
      raise 'Unknown specialization format' unless fixture.fetch('format') == 'circt.conformance.specialization.v1'

      names = CIRCT::NativeCore.request('specialize', fixture.fetch('request')).fetch('names')
      raise 'Changed specialization symbols' unless names == fixture.fetch('names')

      raise 'Unexpected firtool version' unless CIRCT::Verifier::RELEASE == corpus.fetch(:firtool)
    end
    corpus.fetch(:cases).each do |test|
      name = test.fetch(:request).fetch(:top)
      component = const_get(name, false)
      reference(component, test.fetch(:vectors))
      compiled(component, test) unless RHDL.minimal_runtime?
      puts "Verified #{name} on #{RHDL.minimal_runtime? ? 'Ruby' : 'Ruby, compiled DSL and both FIRRTL generations'}"
    end
  end
end

Construction.run
