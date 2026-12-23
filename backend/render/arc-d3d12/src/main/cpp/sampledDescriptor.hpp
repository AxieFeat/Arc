#pragma once

#include <cstdint>
#include <stdexcept>

// An SRV describes one immutable texture allocation, not its current resource state.
// The owning heap can be recycled only after its fence; the command batch has a new serial on reuse.
class SampledDescriptor {
    std::uint64_t batch = 0;
    unsigned slot = 0;

public:
    template<class Write>
    unsigned resolve(std::uint64_t nextBatch, unsigned& cursor, unsigned capacity, Write write) {
        if (batch == nextBatch) return slot;
        if (cursor >= capacity) throw std::length_error("Frame descriptor capacity exceeded");

        write(cursor);
        slot = cursor++;
        batch = nextBatch;
        return slot;
    }
};
