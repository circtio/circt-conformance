# frozen_string_literal: true

# Independent integer and edge model for reviewing the vectors. This test
# runs in the corpus checkout with only the Ruby standard library.
require 'json'

def arithmetic(a, b)
  left = (a + 16) % 32 - 16
  right = (b + 16) % 32 - 16
  # Ruby integer division rounds down. Signed RTL truncates toward zero.
  quotient = right.zero? ? 0 : (left.abs / right.abs) * (left * right <=> 0)
  remainder = right.zero? ? 0 : left - quotient * right
  { sum: a + b, quotient: b.zero? ? 0 : a / b, shifted: a >> b, less: left < right ? 1 : 0,
    signed_quotient: quotient % 32, remainder: remainder % 32 }
end

root = File.expand_path('..', __dir__)
corpus = JSON.parse(File.read(File.join(root, 'construction.json')), symbolize_names: true)
raise 'Unknown construction format' unless corpus.fetch(:format) == 'circt.conformance.construction.v2'
cases = corpus.fetch(:cases)
raise 'Missing construction cases' unless cases.map { |c| c.dig(:request, :top) }.sort == %w[Accumulate Arithmetic Pair Store]

cases.each do |test|
  name = test.fetch(:request).fetch(:top)
  source = File.read(File.join(root, 'construction', "#{name}.fir"))
  raise "Invalid #{name} header" unless source.start_with?("FIRRTL version #{corpus.fetch(:firrtl)}\ncircuit #{name}:")

  request = test.fetch(:request)
  raise "Expected typed construction for #{name}" unless request.fetch(:format) == 'circt.construction.v2'
  modules = request.fetch(:modules)
  raise "Unknown top #{name}" unless modules.last.fetch(:name) == name
  modules.each do |mod|
    mod.fetch(:items).each { |item| item.fetch(:op) }
    mod.fetch(:body).each { |action| action.fetch(:op) }
  end

  register = nil
  words = [17, 9, 27]
  clock = 0
  vectors = test.fetch(:vectors)
  raise "No vectors for #{name}" if vectors.empty?

  vectors.each_with_index do |vector, index|
    pins = vector.fetch(:inputs)
    rising = clock.zero? && pins[:clock] == 1
    clock = pins.fetch(:clock, 0)
    raise "Unexpected #{name} commit #{index}" unless rising == vector.fetch(:commit, false)

    expected = case name
               when 'Arithmetic'
                 arithmetic(pins.fetch(:a), pins.fetch(:b))
               when 'Accumulate'
                 if pins.fetch(:rst_n).zero?
                   register = 5
                 elsif rising && pins.fetch(:en) == 1
                   register = (register + pins.fetch(:d)) % 32
                 end
                 { q: register }
               when 'Store'
                 address = pins.fetch(:addr)
                 words[address] = pins.fetch(:d) if rising && pins.fetch(:we) == 1 && address < words.size
                 { q: words.fetch(address, 0) }
               when 'Pair'
                 { q: ((pins.fetch(:x) + pins.fetch(:y)) % 16) ^ 5 }
               end
    raise "Unexpected #{name} outputs #{index}, expected #{expected}" unless vector.fetch(:outputs) == expected
  end
  puts "Verified #{name} (#{vectors.size} vectors)"
end
