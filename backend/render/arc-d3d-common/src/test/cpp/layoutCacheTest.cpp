#include "../../main/cpp/layoutCache.hpp"
#include <array>
#include <cassert>
#include <cstdlib>
#include <new>
#include <stdexcept>
#include <variant>

namespace {
    unsigned allocations;
}

void* operator new(std::size_t bytes) {
    ++allocations;
    if (void* data = std::malloc(bytes ? bytes : 1)) return data;
    throw std::bad_alloc();
}

void operator delete(void* data) noexcept { std::free(data); }
void operator delete(void* data, std::size_t) noexcept { std::free(data); }

int main() {
    d3d::LayoutCache<std::monostate, unsigned> program;
    std::array<unsigned, 10> input{0, 0, 0, 4, 0, 1, 0, 16, 2, 0};
    unsigned created = 0;
    const auto get = [&](std::span<const unsigned> layout) {
        return program.resolve({{}, std::as_bytes(layout)}, [&] { return ++created; });
    };
    assert(get(input) == 1);
    input[5] = 2;
    assert(get(input) == 2);
    const auto warmed = allocations;
    for (unsigned i = 0; i < 20000; ++i) {
        input[5] = 1 + (i & 1);
        assert(get(input) == input[5]);
    }
    assert(allocations == warmed);
    assert(get(std::span(input).first(5)) == 3);
    assert(get({}) == 4);
    input[5] = 3;
    try {
        program.resolve({{}, std::as_bytes(std::span(input))}, []() -> unsigned { throw std::runtime_error("create"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    assert(get(input) == 5);
    unsigned visits = 0;
    program.each([&](unsigned value) { assert(value != 0); ++visits; });
    assert(visits == 5);
}
