#pragma once

#include <optional>

// Driver state is remembered only after its setter succeeds.
template<class Value>
class LastBinding {
    std::optional<Value> previous;

public:
    template<class Set>
    void bind(const Value& value, Set set) {
        if (previous && *previous == value) return;
        set();
        previous = value;
    }
};
