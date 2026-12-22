#include "../../main/cpp/rasterPipelines.hpp"
#include <array>
#include <cassert>
#include <cstdlib>
#include <new>
#include <stdexcept>

namespace {
    unsigned allocations;
}

void* operator new(std::size_t size) {
    ++allocations;
    if (void* data = std::malloc(size ? size : 1)) return data;
    throw std::bad_alloc();
}

void operator delete(void* data) noexcept { std::free(data); }
void operator delete(void* data, std::size_t) noexcept { std::free(data); }

int main() {
    RasterPipelines<unsigned> cache;
    unsigned builds = 0;
    const auto color = RasterPipelineState::of(16, 3, true, false);
    const auto depth = RasterPipelineState::of(16, 3, true, true);
    std::array<unsigned, 10> mesh{0, 0, 0, 6, 0, 1, 1, 12, 4, 1};
    const auto query = [&](RasterPipelineState state, std::span<const unsigned> layout) {
        return cache.resolve({state, std::as_bytes(layout)}, [&] { return ++builds; });
    };
    assert(query(color, mesh) == 1);
    mesh.back() = 0; // Owned cache key must not alias the caller's reusable packet.
    assert(query(color, mesh) == 2);
    const auto warmed = allocations;
    for (unsigned i = 0; i < 20000; ++i) {
        mesh.back() = i & 1;
        assert(query(color, mesh) == (mesh.back() ? 1u : 2u));
    }
    assert(allocations == warmed && builds == 2);
    assert(query(RasterPipelineState::of(16 | 4 | 8 | (5u << 10), 3, true, false), mesh) == 1);
    assert(query(depth, mesh) == 3);
    assert(query(RasterPipelineState::of(16 | 4, 3, true, true), mesh) == 4);
    assert(query(RasterPipelineState::of(16, 2, true, false), mesh) == 5);
    assert(query(RasterPipelineState::of(16, 3, false, false), mesh) == 6);
    assert(query(color, std::span(mesh).first(5)) == 7);
    std::rotate(mesh.begin(), mesh.begin() + 5, mesh.end());
    assert(query(color, mesh) == 8);
    assert(query(color, {}) == 9);
    assert(query(color, {}) == 9);

    mesh[1] = 4;
    try {
        cache.resolve({color, std::as_bytes(std::span(mesh))}, []() -> unsigned { throw std::runtime_error("create"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    unsigned visits = 0;
    cache.each([&](unsigned value) { assert(value != 0); ++visits; });
    assert(visits == 9 && query(color, mesh) == 10);
    assert(query(color, mesh) == 10);
}
