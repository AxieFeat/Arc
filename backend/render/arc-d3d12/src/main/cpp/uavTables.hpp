#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <stdexcept>
#include <unordered_map>

// One immutable native allocation and the exact view exposed to the shader. The allocation stays
// alive via the device's resource map or the batch's retirement fence; the cache does not own it.
struct UavView {
    std::uintptr_t allocation = 0;
    std::uint32_t first = 0, words = 0;

    static UavView of(const void* resource, std::uint32_t first = 0, std::uint32_t words = 0) {
        return {reinterpret_cast<std::uintptr_t>(resource), first, words};
    }

    static UavView raw(const void* resource, std::uint32_t bytes, std::uint32_t first, std::uint32_t words) {
        const auto capacity = bytes / sizeof(std::uint32_t);
        if (!resource || !words || words > capacity || first > capacity - words) throw std::invalid_argument("Invalid raw UAV range");
        return of(resource, first, words);
    }

    bool operator==(const UavView&) const = default;
};

// Tables cannot move or be overwritten while a submitted command list may still reference them.
// Keep one cache per heap/batch and root-table layout; contents of a resource are not part of its view.
template<unsigned Width>
class UavTables {
    static_assert(Width > 0);

public:
    static constexpr unsigned width = Width;
    using Key = std::array<UavView, Width>;

private:
    struct Hash {
        std::size_t operator()(const Key& key) const noexcept {
            std::size_t hash = 0;
            const auto mix = [&](std::size_t value) { hash ^= value + 0x9e3779b9u + (hash << 6) + (hash >> 2); };
            for (const auto& view : key) {
                mix(view.allocation);
                if (view.allocation) {
                    mix(view.first);
                    mix(view.words);
                }
            }
            return hash;
        }
    };
    std::unordered_map<Key, unsigned, Hash> tables;

public:
    template<class Write, class Prepare>
    unsigned bind(const Key& key, unsigned& cursor, unsigned capacity, Write write, Prepare prepare) {
        auto found = tables.find(key);
        if (found == tables.end()) {
            if (cursor > capacity || Width > capacity - cursor) throw std::length_error("Frame descriptor capacity exceeded");
            write(cursor);
            found = tables.emplace(key, cursor).first;
            cursor += Width;
        }
        const auto slot = found->second;
        // A cache hit reuses descriptors, not UAV states, write revisions or synchronization.
        prepare();
        return slot;
    }

    void recycleAfterFence() { tables.clear(); }
};

using ComputeUavTables = UavTables<8>;
using RayUavTables = UavTables<2>;
