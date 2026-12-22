#pragma once

#include <optional>

// A command-list setter is remembered only after it has actually been recorded.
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
