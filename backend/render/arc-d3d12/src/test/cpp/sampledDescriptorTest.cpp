#include "../../main/cpp/sampledDescriptor.hpp"
#include <cassert>

// Runs on any C++20 host; no GPU or Windows SDK is required.
int main() {
    SampledDescriptor texture, empty, another;
    unsigned cursor = 0, writes = 0;
    const auto write = [&](unsigned slot) { assert(slot == cursor); ++writes; };

    // Graphics and compute/ray descriptors occupy the same cursor. A full heap can still serve cache hits.
    assert(texture.resolve(1, cursor, 4, write) == 0);
    cursor += 2;
    assert(empty.resolve(1, cursor, 4, write) == 3);
    for (unsigned draw = 0; draw < 20000; ++draw) {
        assert(texture.resolve(1, cursor, 4, write) == 0);
        assert(empty.resolve(1, cursor, 4, write) == 3);
    }
    assert(cursor == 4 && writes == 2);
    try {
        another.resolve(1, cursor, 4, write);
        return 1;
    } catch (const std::length_error&) { }
    assert(cursor == 4 && writes == 2);

    // Reusing a heap cannot reuse the previous batch's slot. Failed writes must not poison the cache.
    cursor = 0;
    assert(empty.resolve(2, cursor, 4, write) == 0);
    try {
        texture.resolve(2, cursor, 4, [](unsigned) { throw std::runtime_error("test"); });
        return 1;
    } catch (const std::runtime_error&) { }
    assert(cursor == 1);
    assert(texture.resolve(2, cursor, 4, write) == 1);
    assert(another.resolve(2, cursor, 4, write) == 2);
    assert(cursor == 3 && writes == 5);
}
