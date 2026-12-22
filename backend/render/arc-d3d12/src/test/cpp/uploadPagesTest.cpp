#include "../../main/cpp/uploadPages.hpp"
#include <cassert>
#include <memory>
#include <vector>

// Standalone C++20 fixture: fake committed resources and fences, no Windows SDK or GPU.
namespace {
    using Page = std::shared_ptr<std::vector<std::uint8_t>>;

    struct Recorder {
        std::vector<std::weak_ptr<std::vector<std::uint8_t>>> lifetime;

        Page create(std::uint32_t size) {
            auto page = std::make_shared<std::vector<std::uint8_t>>(size);
            lifetime.emplace_back(page);
            return page;
        }
    };

    void smallBufferWrites() {
        UploadPages<Page> arena;
        Recorder recorder;
        const auto create = [&](auto bytes) { return recorder.create(bytes); };
        for (std::uint32_t i = 0; i < 8192; ++i) {
            const auto part = arena.reserve(4, 1, create);
            assert(part.offset == i * 4);
            (*part.page)[part.offset] = std::uint8_t(i);
        }
        // The former 512-byte alignment fit 4,096 of these writes, then made 4,096 dedicated heaps.
        assert(recorder.lifetime.size() == 1);

        const auto raw = arena.reserve(3, 1, create);
        const auto instances = arena.reserve(64, 16, create);
        const auto texture = arena.reserve(768, 512, create);
        assert(instances.offset == 32784 && texture.offset == 33280);
        assert(raw.page == instances.page && instances.page == texture.page);
        for (std::uint32_t i = 0; i < 8192; ++i) assert((*texture.page)[i * 4] == std::uint8_t(i));
    }

    void fenceOwnsOverflowPages() {
        Recorder recorder;
        const auto create = [&](auto bytes) { return recorder.create(bytes); };
        {
            UploadPages<Page, 64> arena;
            const auto primary = arena.reserve(55, 1, create);
            const auto large = arena.reserve(1024, 16, create);
            const auto tail = arena.reserve(4, 4, create);
            const auto spill = arena.reserve(8, 8, create);
            const auto anotherLarge = arena.reserve(513, 16, create);
            const auto packed = arena.reserve(4, 16, create);
            assert(primary.page == tail.page && tail.offset == 56 && large.page->size() == 1024);
            assert(spill.page == packed.page && packed.offset == 16 && anotherLarge.page->size() == 513);
            assert(recorder.lifetime.size() == 4);
            for (const auto& page : recorder.lifetime) assert(!page.expired());

            try {
                arena.reserve(63, 1, [](auto) -> Page { throw std::bad_alloc(); });
                assert(false);
            } catch (const std::bad_alloc&) { }
            assert(arena.reserve(1, 1, create).offset == 20); // failed rollover did not advance the cursor

            arena.recycleAfterFence();
            assert(!recorder.lifetime.front().expired());
            for (std::size_t i = 1; i < recorder.lifetime.size(); ++i) assert(recorder.lifetime[i].expired());
            const auto next = arena.reserve(64, 1, create);
            assert(recorder.lifetime.size() == 4 && next.offset == 0 && next.page == primary.page);
        }
        assert(recorder.lifetime.front().expired());
    }

    void invalidRequests() {
        UploadPages<Page, 64> arena;
        const auto unexpected = [](auto) -> Page { assert(false); return {}; };
        for (auto alignment : {0U, 3U, 128U}) {
            try {
                arena.reserve(1, alignment, unexpected);
                assert(false);
            } catch (const std::invalid_argument&) { }
        }
        try {
            arena.reserve(0, 1, unexpected);
            assert(false);
        } catch (const std::invalid_argument&) { }
        // A near-UINT_MAX cursor must not wrap on alignment and hand out offset zero twice.
        UploadPages<int, UINT32_MAX> huge;
        unsigned allocations = 0;
        const auto make = [&](auto) { return ++allocations; };
        const auto first = huge.reserve(UINT32_MAX - 2, 1, make);
        const auto spill = huge.reserve(4, 512, make);
        assert(first.offset == 0 && spill.offset == 0 && first.page != spill.page && allocations == 2);
        assert(huge.reserve(4, 4, make).offset == 4);
    }
}

int main() {
    smallBufferWrites();
    fenceOwnsOverflowPages();
    invalidRequests();
}
