#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <stdexcept>

constexpr std::size_t rayParameterWords = 32;
constexpr std::uint32_t queryGroupSize = 8;

template<class Word, class Read>
std::array<Word, rayParameterWords> readRayParameters(std::size_t count, Read read) {
    static_assert(sizeof(Word) == 4);
    if (count > rayParameterWords) throw std::invalid_argument("DXR accepts at most 32 parameter words");
    std::array<Word, rayParameterWords> words{};
    if (count) read(words.data(), count);
    return words;
}

constexpr std::uint32_t queryGroups(std::uint32_t extent) {
    return extent / queryGroupSize + (extent % queryGroupSize != 0);
}
