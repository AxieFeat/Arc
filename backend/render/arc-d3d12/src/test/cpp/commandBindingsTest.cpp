#include "../../main/cpp/commandBindings.hpp"
#include <cassert>
#include <stdexcept>

int main() {
    int graphicsRoot{}, computeRoot{}, rayRoot{}, pso{};
    std::array<std::uint32_t, 48> values{};
    CommandBindings state;
    unsigned setters = 0, draws = 0;
    const auto set = [&] { ++setters; };
    const auto draw = [&] {
        state.graphics.bindSignature(&graphicsRoot, set);
        state.pipeline.bind({&pso, false}, set);
        state.graphics.bindConstants(0, values, set);
        state.graphics.bindTable(1, 0, set);
        ++draws;
    };
    for (unsigned i = 0; i < 10000; ++i) draw();
    assert(draws == 10000 && setters == 4); // The former direct path issued all 40,000 setters.

    // Root constants are opaque words: distinct NaN payloads and negative zero are not equal.
    for (auto bits : {0x80000000u, 0x7fc00001u, 0x7fc00002u}) {
        values.back() = bits;
        draw();
        draw();
    }
    assert(setters == 7);

    state.compute.bindSignature(&computeRoot, set);
    state.compute.bindTable(1, 0, set);
    state.compute.bindConstants(0, values, set);
    assert(setters == 10);
    draw();
    assert(setters == 10); // Graphics state was not invalidated by compute root changes.

    std::array<std::uint32_t, 32> rayWords{};
    state.compute.bindSignature(&rayRoot, set);
    state.compute.bindResource(0, 100, set);
    state.compute.bindConstants(1, rayWords, set);
    state.compute.bindTable(2, 0, set);
    state.pipeline.bind({&pso, true}, set);
    assert(setters == 15);
    state.compute.bindSignature(&rayRoot, set);
    state.compute.bindResource(0, 100, set);
    state.compute.bindConstants(1, rayWords, set);
    state.compute.bindTable(2, 0, set);
    state.pipeline.bind({&pso, true}, set);
    assert(setters == 15);
    draw();
    assert(setters == 16); // Restore graphics PSO after SetPipelineState1; graphics root is still valid.

    state.compute.bindSignature(&computeRoot, set);
    state.compute.bindTable(1, 0, set);
    state.compute.bindConstants(0, values, set);
    assert(setters == 19);
    state.compute.bindConstants(1, values, set);
    state.compute.bindTable(2, 0, set);
    assert(setters == 21); // Equal data at a different root parameter must be set.

    try {
        state.graphics.bindTable(1, 5, [] { throw std::runtime_error("test setter"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    state.graphics.bindTable(1, 5, set);
    assert(setters == 22);

    state = {}; // Command list reset/descriptor heap replacement invalidates every cached binding.
    draw();
    assert(setters == 26);
}
