#include "../../main/cpp/bufferCopy.hpp"
#include <cassert>
#include <vector>

// Standalone C++20 fixture; no Windows SDK or GPU is required.
// The recorder models CopySubresourceRegion: source and destination must be different subresources.
int main() {
    using Bytes = std::vector<std::uint8_t>;
    constexpr auto count = d3d11::maxCopyScratch + 19;
    Bytes source(2 * count + 1), destination(count, 0), temporary;
    for (std::uint32_t i = 0; i < source.size(); ++i) source[i] = std::uint8_t((i * 13 + i / 97) % 251);
    unsigned scratchRequests = 0, commands = 0;
    const auto scratch = [&](std::uint32_t bytes) {
        ++scratchRequests;
        assert(bytes && bytes <= d3d11::maxCopyScratch);
        temporary.resize(bytes);
        return &temporary;
    };
    const auto copy = [&](Bytes* src, std::uint32_t from, Bytes* dst, std::uint32_t to, std::uint32_t bytes) {
        assert(src != dst && bytes && from <= src->size() && bytes <= src->size() - from);
        assert(to <= dst->size() && bytes <= dst->size() - to);
        ++commands;
        std::copy_n(src->begin() + from, bytes, dst->begin() + to);
    };
    const auto original = source;

    d3d11::copyBufferRange(&source, 1, &destination, 0, count, scratch, copy);
    assert(std::equal(destination.begin(), destination.end(), original.begin() + 1));
    assert(commands == 1 && scratchRequests == 0);

    // Copy adjacent disjoint ranges in both directions. Each needs two round trips and an unaligned tail.
    for (auto from : {1U, count + 1}) {
        source = original;
        auto expected = source;
        const auto to = from == 1 ? count + 1 : 1;
        std::copy_n(original.begin() + from, count, expected.begin() + to);
        commands = scratchRequests = 0;
        d3d11::copyBufferRange(&source, from, &source, to, count, scratch, copy);
        assert(expected == source && commands == 4 && scratchRequests == 1);
    }

    commands = scratchRequests = 0;
    d3d11::copyBufferRange(&source, 1, &source, 1, 0, scratch, copy);
    try {
        d3d11::copyBufferRange(&source, 1, &source, count, count, scratch, copy);
        return 1;
    } catch (const std::invalid_argument&) { }
    assert(commands == 0 && scratchRequests == 0);
}
