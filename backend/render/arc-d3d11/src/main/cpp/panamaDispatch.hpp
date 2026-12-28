#pragma once

#include "../../../../../../arc-native/src/main/cpp/d3d/packetWords.hpp"
#include <bit>
#include <cstdint>

namespace d3d11::panama {
    // Validate both signed word counts before reading either borrowed pointer.
    template<class Storage, class Submit>
    void dispatchPacket(std::array<std::int32_t, 3> groups, const std::int32_t* slots, std::int32_t slotWords,
            const std::int32_t* constants, std::int32_t constantWords, Submit submit) {
        static_assert(sizeof(Storage) == 3 * sizeof(std::int32_t));
        for (auto count : groups) {
            if (count < 1 || count > 65535) throw std::invalid_argument("Invalid dispatch groups");
        }
        std::array<Storage, 8> resources;
        std::array<std::int32_t, 48> values{};
        if (!slots || slotWords <= 0 || slotWords % 3 || std::size_t(slotWords) > resources.size() * 3)
            throw std::invalid_argument("Invalid dispatch bindings");
        if (constantWords < 0 || std::size_t(constantWords) > values.size() || (constantWords && !constants))
            throw std::invalid_argument("Invalid dispatch constants");

        const auto active = readPacketRecords<std::int32_t>(resources, std::size_t(slotWords),
            [&](std::int32_t* words, std::size_t length) { std::memcpy(words, slots, length * sizeof(*slots)); });
        if (constantWords) std::memcpy(values.data(), constants, std::size_t(constantWords) * sizeof(*constants));
        submit(std::bit_cast<std::array<std::uint32_t, 3>>(groups), active, values);
    }
}
