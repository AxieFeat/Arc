#include "../../main/cpp/uavTables.hpp"
#include <cassert>
#include <vector>

// The recorder stands in for writes into a shader-visible heap, not for D3D12 execution.
namespace {
    void repeatedBindings() {
        ComputeUavTables compute;
        RayUavTables rays;
        int buffer{}, other{}, image{};
        ComputeUavTables::Key first{};
        first[0] = UavView::of(&buffer, 0, 64);
        first[1] = UavView::of(&other, 2, 8);
        const auto second = [&] { auto copy = first; std::swap(copy[0], copy[1]); return copy; }();
        const RayUavTables::Key ray{UavView::of(&image), UavView::of(&buffer, 0, 64)};
        unsigned cursor = 1, prepares = 0, rayPrepares = 0;
        std::vector<unsigned> computeWrites, rayWrites;
        // The first heap slot belongs to a raster SRV. Multiple shader layouts share the same cursor.
        constexpr unsigned capacity = 1 + 2 * ComputeUavTables::width + RayUavTables::width;
        for (unsigned i = 0; i < 20000; ++i) {
            bool writable = false; // a draw/copy between dispatches may have changed the resource state
            const auto slot = compute.bind(i % 2 ? second : first, cursor, capacity,
                [&](unsigned offset) { computeWrites.push_back(offset); },
                [&] { writable = true; ++prepares; });
            assert(slot == (i % 2 ? 11 : 1) && writable);
            const auto raySlot = rays.bind(ray, cursor, capacity,
                [&](unsigned offset) { rayWrites.push_back(offset); }, [&] { ++rayPrepares; });
            assert(raySlot == 9);
        }
        assert((computeWrites == std::vector<unsigned>{1, 11}) && (rayWrites == std::vector<unsigned>{9}));
        assert(prepares == 20000 && rayPrepares == 20000 && cursor == capacity);

        const auto reject = [&](const ComputeUavTables::Key& changed) {
            try {
                compute.bind(changed, cursor, capacity, [](auto) { assert(false); }, [] { assert(false); });
                assert(false);
            } catch (const std::length_error&) { }
            assert(cursor == capacity);
        };
        auto changed = first; ++changed[0].first; reject(changed);
        changed = first; ++changed[0].words; reject(changed);
        changed = first; changed[1] = {}; reject(changed);
        changed = first; changed[0] = UavView::of(&image, 0, 64); reject(changed);
    }

    void checkedRanges() {
        int allocation{};
        assert(UavView::raw(&allocation, 64, 15, 1) == UavView::of(&allocation, 15, 1));
        const auto reject = [&](std::uint32_t first, std::uint32_t words) {
            try {
                UavView::raw(&allocation, 64, first, words);
                assert(false);
            } catch (const std::invalid_argument&) { }
        };
        reject(0, 0); reject(15, 2); reject(UINT32_MAX, 2); reject(1, UINT32_MAX);
        try {
            UavView::raw(nullptr, 64, 0, 1);
            assert(false);
        } catch (const std::invalid_argument&) { }
    }

    void resetAndFailures() {
        RayUavTables a, b;
        const RayUavTables::Key key{{{11, 0, 0}, {24, 0, 16}}};
        unsigned cursorA = 0, cursorB = 0, writes = 0, prepares = 0;
        const auto write = [&](unsigned) { ++writes; };
        const auto prepare = [&] { ++prepares; };
        try {
            a.bind(key, cursorA, 2, [](auto) { throw std::runtime_error("descriptor creation failed"); }, prepare);
            assert(false);
        } catch (const std::runtime_error&) { }
        assert(cursorA == 0 && prepares == 0);
        try {
            a.bind(key, cursorA, 2, write, [] { throw std::runtime_error("resource preparation failed"); });
            assert(false);
        } catch (const std::runtime_error&) { }
        assert(cursorA == 2 && writes == 1);
        assert(a.bind(key, cursorA, 2, write, prepare) == 0 && writes == 1 && prepares == 1);
        assert(b.bind(key, cursorB, 2, write, prepare) == 0 && writes == 2);
        // Heap A completed. Recycling its descriptors must not invalidate heap B's in-flight table.
        a.recycleAfterFence();
        cursorA = 1;
        assert(b.bind(key, cursorB, 2, write, prepare) == 0 && writes == 2);
        assert(a.bind(key, cursorA, 3, write, prepare) == 1 && writes == 3 && cursorA == 3);
    }
}

int main() {
    repeatedBindings();
    checkedRanges();
    resetAndFailures();
}
