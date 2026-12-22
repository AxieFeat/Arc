#pragma once

#include <algorithm>
#include <cstddef>
#include <cstring>
#include <map>
#include <span>
#include <utility>
#include <vector>

namespace d3d {
    template<class State>
    struct LayoutView {
        State state;
        std::span<const std::byte> attributes;
    };

    template<class State>
    struct LayoutKey {
        State state;
        std::vector<std::byte> attributes;

        operator LayoutView<State>() const { return {state, attributes}; }
    };

    template<class State>
    struct LayoutOrder {
        using is_transparent = void;

        bool operator()(LayoutView<State> a, LayoutView<State> b) const {
            if (a.state != b.state) return a.state < b.state;
            const auto size = std::min(a.attributes.size(), b.attributes.size());
            const int cmp = size ? std::memcmp(a.attributes.data(), b.attributes.data(), size) : 0;
            return cmp ? cmp < 0 : a.attributes.size() < b.attributes.size();
        }
    };

    // Driver state objects own an immutable copy of the layout, but a lookup only borrows it.
    template<class State, class Value>
    class LayoutCache {
        std::map<LayoutKey<State>, Value, LayoutOrder<State>> entries;

    public:
        template<class Create>
        Value& resolve(LayoutView<State> view, Create create) {
            const auto next = entries.lower_bound(view);
            if (next != entries.end() && !LayoutOrder<State>{}(view, next->first)) return next->second;
            auto value = create();
            std::vector<std::byte> owned;
            if (!view.attributes.empty()) owned.assign(view.attributes.begin(), view.attributes.end());
            return entries.emplace_hint(next, LayoutKey<State>{view.state, std::move(owned)}, std::move(value))->second;
        }

        template<class Visit>
        void each(Visit visit) const {
            for (const auto& entry : entries) visit(entry.second);
        }
    };
}
