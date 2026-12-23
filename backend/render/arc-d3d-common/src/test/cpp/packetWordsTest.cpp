#include "../../../../../../arc-native/src/main/cpp/d3d/packetWords.hpp"
#include <cassert>
#include <cstdint>
#include <limits>

int main() {
    struct Attribute {
        std::uint32_t location, binding, offset, format, step;
    };
    struct Storage {
        std::uint32_t id, first, count;
    };
    std::array<Attribute, 32> attributes;
    std::array<Storage, 8> resources;
    unsigned reads = 0;
    const auto read = [&](std::int32_t* words, std::size_t size) {
        ++reads;
        for (std::size_t i = 0; i < size; ++i) words[i] = -1 - std::int32_t(i);
    };
    for (unsigned i = 0; i < 10000; ++i) {
        const auto all = readPacketRecords<std::int32_t>(attributes, 160, read);
        assert(all.size() == 32 && all.front().location == UINT32_MAX && all.back().step == UINT32_MAX - 159);
        const auto partial = readPacketRecords<std::int32_t>(resources, 3, read);
        assert(partial.size() == 1 && partial.front().count == UINT32_MAX - 2);
    }
    assert(reads == 20000);
    assert(readPacketRecords<std::int32_t>(attributes, 0, read).empty());
    for (std::size_t size : {std::size_t(1), std::size_t(159), std::size_t(165), std::numeric_limits<std::size_t>::max()}) {
        try {
            readPacketRecords<std::int32_t>(attributes, size, read);
            assert(false);
        } catch (const std::invalid_argument&) { }
    }
    try {
        readPacketRecords<std::int32_t>(resources, 27, read);
        assert(false);
    } catch (const std::invalid_argument&) { }
    assert(reads == 20000);
}
