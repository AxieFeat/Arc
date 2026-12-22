#pragma once

#include <algorithm>
#include <cstdint>
#include <stdexcept>

namespace d3d11 {
    // Limit temporary GPU memory independently of the size of the user's buffer.
    constexpr std::uint32_t maxCopyScratch = 1024 * 1024;

    template<class Buffer, class Scratch, class Copy>
    void copyBufferRange(Buffer source, std::uint32_t from, Buffer destination, std::uint32_t to,
            std::uint32_t size, Scratch scratch, Copy copy) {
        if (!size) return;
        if (source != destination) {
            copy(source, from, destination, to, size);
            return;
        }
        if (size > (from < to ? to - from : from - to)) throw std::invalid_argument("Overlapping buffer copy");

        // A D3D11 buffer has a single subresource: even disjoint ranges cannot be copied directly.
        const auto capacity = std::min(size, maxCopyScratch);
        const auto temporary = scratch(capacity);
        for (std::uint32_t offset = 0; offset < size;) {
            const auto count = std::min(capacity, size - offset);
            copy(source, from + offset, temporary, 0, count);
            copy(temporary, 0, destination, to + offset, count);
            offset += count;
        }
    }
}
