#pragma once

#include "lastBinding.hpp"
#include <array>
#include <cstddef>
#include <cstdint>
#include <cstring>

struct RootLocation {
    unsigned parameter;
    std::uint64_t value;
    bool operator==(const RootLocation&) const = default;
};

// Graphics and compute have independent root signatures and root arguments.
// Changing a signature stales its arguments, not those of the other stage.
class RootBindings {
    const void* signature = nullptr;
    LastBinding<RootLocation> table;
    LastBinding<RootLocation> resource;
    std::array<std::uint32_t, 48> words{};
    std::size_t count = 0;
    unsigned parameter = 0;

public:
    template<class Set>
    void bindSignature(const void* next, Set set) {
        if (signature == next) return;
        set();
        signature = next;
        table = {};
        resource = {};
        count = 0;
    }

    template<class Word, std::size_t Size, class Set>
    void bindConstants(unsigned slot, const std::array<Word, Size>& data, Set set) {
        static_assert(sizeof(Word) == sizeof(std::uint32_t) && Size > 0 && Size <= 48);
        // Keep the 32-bit wire representation: signed zero and distinct NaN payloads are observable.
        if (count == Size && parameter == slot && std::memcmp(words.data(), data.data(), sizeof(Word) * Size) == 0) return;
        set();
        std::memcpy(words.data(), data.data(), sizeof(Word) * Size);
        count = Size;
        parameter = slot;
    }

    template<class Set>
    void bindTable(unsigned slot, std::uint64_t handle, Set set) {
        table.bind({slot, handle}, set);
    }

    template<class Set>
    void bindResource(unsigned slot, std::uint64_t address, Set set) {
        resource.bind({slot, address}, set);
    }
};

struct BoundPipeline {
    const void* object;
    bool rayState;
    bool operator==(const BoundPipeline&) const = default;
};

struct CommandBindings {
    RootBindings graphics, compute;
    // Unlike root arguments, SetPipelineState/SetPipelineState1 share the active pipeline.
    LastBinding<BoundPipeline> pipeline;
};
