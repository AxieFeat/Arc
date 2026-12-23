#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>

namespace d3d11 {
    // All graphics and compute stages read the same private CONSTANT_BUFFER. Keep its actual
    // contents separate from the context's binding state (ClearState may unbind but does not write).
    template<std::size_t Count>
    class ConstantUpload {
        std::array<std::uint32_t, Count> previous{};
        bool initialized = false;

    public:
        template<class Word, class Write>
        void update(const std::array<Word, Count>& words, Write write) {
            static_assert(sizeof(Word) == sizeof(std::uint32_t));
            constexpr auto bytes = Count * sizeof(Word);
            if (initialized && std::memcmp(previous.data(), words.data(), bytes) == 0) return;
            initialized = false;
            write();
            std::memcpy(previous.data(), words.data(), bytes);
            initialized = true;
        }
    };
}
