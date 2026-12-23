#include "../../main/cpp/rawBufferViews.hpp"
#include <cassert>
#include <limits>
#include <memory>

int main() {
    using View = std::shared_ptr<unsigned>;
    using Views = d3d11::RawBufferViews<View>;
    Views first(128), second(128);
    unsigned creates = 0, dispatches = 0;
    const auto create = [&](unsigned, unsigned) { return std::make_shared<unsigned>(++creates); };
    for (unsigned i = 0; i < 20000; ++i) {
        const auto a = first.resolve(0, 8, create);
        const auto b = second.resolve(i & 1, 8, create);
        assert(a && b && a != b);
        ++dispatches;
    }
    assert(dispatches == 20000 && creates == 3); // Previously two native views per dispatch.
    auto original = first.resolve(0, 8, create);
    assert(*first.resolve(0, 7, create) != *original);
    // Filling the remaining six slots makes the original the next evictee.
    for (unsigned offset = 1; offset <= 6; ++offset) first.resolve(offset, 7, create);
    try {
        first.resolve(7, 7, [](unsigned, unsigned) -> View { throw std::runtime_error("create"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    assert(first.resolve(0, 8, create) == original);
    const auto before = creates;
    first.resolve(7, 7, create);
    assert(creates == before + 1 && original.use_count() == 1); // Earlier slot reference survives eviction.
    assert(first.resolve(0, 8, create) != original);
    assert(*original == 1);

    const auto invalid = [&](unsigned start, unsigned count) {
        const auto beforeFailure = creates;
        try {
            first.resolve(start, count, create);
            assert(false);
        } catch (const std::invalid_argument&) { }
        assert(creates == beforeFailure);
    };
    invalid(0, 0);
    invalid(0, 33);
    invalid(31, 2);
    invalid(std::numeric_limits<unsigned>::max(), 2);
    assert(first.resolve(31, 1, create));

    std::weak_ptr<unsigned> expired;
    {
        Views temporary(4);
        expired = temporary.resolve(0, 1, create);
        assert(!expired.expired());
    }
    assert(expired.expired()); // Releasing the buffer also releases its bounded native view cache.
}
