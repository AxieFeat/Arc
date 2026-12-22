#pragma once

#include <array>
#include <cstdint>

// State changes retain their original ordering, even if an operation fails after preparing one resource.
// D3D12's ResourceBarrier accepts an array and does not allocate or return an HRESULT to the caller.
template<class Change, unsigned Capacity, class Collect, class Submit>
void batchTransitions(Collect collect, Submit submit) {
    static_assert(Capacity > 0);
    std::array<Change, Capacity> pending;
    unsigned count = 0;
    const auto flush = [&] {
        if (!count) return;
        const auto ready = count;
        count = 0;
        submit(ready, pending.data());
    };
    try {
        collect([&](const Change& change) {
            pending[count++] = change;
            if (count == Capacity) flush();
        });
    } catch (...) {
        flush();
        throw;
    }
    flush();
}

template<class State, class Change>
void trackTransition(State& current, State next, Change change) {
    if (current == next) return;
    change(current, next);
    current = next;
}

// Ordinary buffers decay to COMMON between ExecuteCommandLists calls, unlike render-target textures.
template<class State, class Change>
void trackBufferTransition(std::uint64_t batch, std::uint64_t& previous, State common, State& current, State next, Change change) {
    if (previous != batch) current = common;
    trackTransition(current, next, change);
    previous = batch;
}
