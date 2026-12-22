#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <stdexcept>
#include <utility>

namespace d3d11 {
    // At most eight ranges per allocation, matching the number of Arc compute slots.
    // The returned view is borrowed; the caller retains it while collecting the rest of the dispatch.
    template<class View>
    class RawBufferViews {
        struct Entry {
            std::uint32_t first = 0, words = 0;
            View view{};
        };

        static constexpr std::size_t capacity = 8;
        std::array<Entry, capacity> entries;
        std::size_t next = 0;
        std::uint32_t limit;

    public:
        explicit RawBufferViews(std::uint32_t bytes) : limit(bytes / sizeof(std::uint32_t)) { }

        template<class Create>
        const View& resolve(std::uint32_t first, std::uint32_t words, Create create) {
            if (!words || words > limit || first > limit - words) throw std::invalid_argument("Invalid D3D11 raw UAV range");
            for (const auto& entry : entries) {
                if (entry.first == first && entry.words == words) return entry.view;
            }
            // A failed native creation must leave the replaced view and eviction cursor intact.
            auto view = create(first, words);
            auto& entry = entries[next];
            entry = {first, words, std::move(view)};
            next = (next + 1) % capacity;
            return entry.view;
        }
    };
}
