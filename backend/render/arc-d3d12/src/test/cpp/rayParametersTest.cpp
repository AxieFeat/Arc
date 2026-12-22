#include "../../main/cpp/rayParameters.hpp"
#include <algorithm>
#include <cassert>

int main() {
    const auto fill = [](std::uint32_t* words, std::size_t count) {
        for (std::size_t i = 0; i < count; ++i) words[i] = UINT32_MAX - std::uint32_t(i);
    };
    const auto full = readRayParameters<std::uint32_t>(32, fill);
    assert(full.front() == UINT32_MAX && full.back() == UINT32_MAX - 31);
    const auto partial = readRayParameters<std::uint32_t>(2, fill);
    assert(partial[0] == UINT32_MAX && partial[1] == UINT32_MAX - 1);
    assert(std::all_of(partial.begin() + 2, partial.end(), [](auto value) { return value == 0; }));
    const auto untouched = [](auto*, auto) { assert(false); };
    const auto empty = readRayParameters<std::int32_t>(0, untouched);
    assert(std::all_of(empty.begin(), empty.end(), [](auto value) { return value == 0; }));
    try {
        readRayParameters<std::int32_t>(33, untouched);
        return 1;
    } catch (const std::invalid_argument&) { }

    static_assert(queryGroups(0) == 0 && queryGroups(1) == 1 && queryGroups(8) == 1 && queryGroups(9) == 2);
    static_assert(queryGroups(UINT32_MAX) == 536870912);
}
