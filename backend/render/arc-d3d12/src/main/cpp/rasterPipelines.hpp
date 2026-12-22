#pragma once

#include "layoutCache.hpp"
#include <compare>

struct RasterPipelineState {
    unsigned flags, topology;
    bool linear, depth;
    auto operator<=>(const RasterPipelineState&) const = default;

    static RasterPipelineState of(unsigned flags, unsigned topology, bool linear, bool depth) {
        // With no depth attachment, depth-test/write and comparison do not affect a draw.
        constexpr unsigned depthFlags = 4u | 8u | (7u << 10);
        return {depth ? flags : flags & ~depthFlags, topology, linear, depth};
    }
};

using RasterPipelineView = d3d::LayoutView<RasterPipelineState>;

template<class Value>
using RasterPipelines = d3d::LayoutCache<RasterPipelineState, Value>;
