#pragma once

#include "lastBinding.hpp"
#include <array>

namespace d3d11 {
    struct VertexStreams {
        std::array<const void*, 2> resources;
        std::array<unsigned, 2> strides, offsets;
        bool operator==(const VertexStreams&) const = default;
    };

    struct IndexStream {
        const void* resource;
        unsigned format, offset;
        bool operator==(const IndexStream&) const = default;
    };

    // Only Arc mutates this immediate context. Bindings retain the COM objects until replaced or
    // cleared. UAV setup must pass through the same IA setters when unbinding vertex/index inputs.
    struct PipelineBindings {
        LastBinding<const void*> blend, depth, raster, layout, vertexShader, pixelShader, sampler;
        LastBinding<const void*> vertexConstants, pixelConstants, computeShader, computeConstants;
        LastBinding<std::array<int, 4>> viewport, scissor;
        LastBinding<unsigned> topology;
        LastBinding<VertexStreams> vertices;
        LastBinding<IndexStream> indices;
    };
}
