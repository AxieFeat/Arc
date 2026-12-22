#pragma once

#include "lastBinding.hpp"
#include <array>
#include <stdexcept>

struct TargetViews {
    const void* color;
    const void* depth;
    bool operator==(const TargetViews&) const = default;
};

struct InputView {
    const void* allocation;
    unsigned offset, size, format; // Vertex stride or index element size.
    bool operator==(const InputView&) const = default;

    static InputView buffer(const void* resource, unsigned capacity, unsigned offset, unsigned format) {
        if (offset > capacity) throw std::invalid_argument("Input view offset exceeds allocation");
        return {resource, offset, capacity - offset, format};
    }

    static InputView indices(const void* resource, unsigned capacity, unsigned offset, unsigned elementSize) {
        if ((elementSize != 2 && elementSize != 4) || offset % elementSize)
            throw std::invalid_argument("Invalid index view format or offset");
        return buffer(resource, capacity, offset, elementSize);
    }
};

// A private Arc command list binds only full-resource RTV/DSVs and two vertex slots.
// Store the underlying retained resources, not reusable CPU descriptor heap handles.
struct RasterBindings {
    LastBinding<TargetViews> targets;
    LastBinding<std::array<int, 4>> viewport, scissor;
    LastBinding<unsigned> topology;
    std::array<LastBinding<InputView>, 2> vertices;
    LastBinding<InputView> index;
};
