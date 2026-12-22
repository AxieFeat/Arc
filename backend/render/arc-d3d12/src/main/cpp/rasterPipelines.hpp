#pragma once

#include <algorithm>
#include <compare>
#include <cstddef>
#include <cstring>
#include <map>
#include <span>
#include <utility>
#include <vector>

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

struct RasterPipelineView {
    RasterPipelineState state;
    std::span<const std::byte> attributes;
};

struct RasterPipelineKey {
    RasterPipelineState state;
    std::vector<std::byte> attributes;

    operator RasterPipelineView() const { return {state, attributes}; }
};

struct RasterPipelineOrder {
    using is_transparent = void;

    bool operator()(RasterPipelineView a, RasterPipelineView b) const {
        if (a.state != b.state) return a.state < b.state;
        const auto size = std::min(a.attributes.size(), b.attributes.size());
        const int cmp = size ? std::memcmp(a.attributes.data(), b.attributes.data(), size) : 0;
        return cmp ? cmp < 0 : a.attributes.size() < b.attributes.size();
    }
};

// A cache hit borrows the caller's layout only for the lookup; a successfully created PSO owns its key.
template<class Value>
class RasterPipelines {
    std::map<RasterPipelineKey, Value, RasterPipelineOrder> entries;

public:
    template<class Create>
    Value& resolve(RasterPipelineView view, Create create) {
        const auto next = entries.lower_bound(view);
        if (next != entries.end() && !RasterPipelineOrder{}(view, next->first)) return next->second;
        auto value = create();
        std::vector<std::byte> owned;
        if (!view.attributes.empty()) owned.assign(view.attributes.begin(), view.attributes.end());
        return entries.emplace_hint(next, RasterPipelineKey{view.state, std::move(owned)}, std::move(value))->second;
    }

    template<class Visit>
    void each(Visit visit) const {
        for (const auto& entry : entries) visit(entry.second);
    }
};
