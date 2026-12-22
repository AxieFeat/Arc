#pragma once
#include <cstdint>

// Validate the Java interval without adding offset and size (which may overflow jint).
inline constexpr bool validReadbackDestination(std::int32_t length, std::int32_t offset, std::int32_t size) noexcept {
    return length >= 0 && offset >= 0 && size >= 0 && size <= length && offset <= length - size;
}

// The map already succeeded. Unmap exactly once even if allocation, packing or delivery fails.
template<class Unmap, class Read>
auto readThenUnmap(Unmap unmap, Read read) {
    struct Guard {
        Unmap& finish;
        ~Guard() noexcept { finish(); }
    } guard{unmap};
    return read();
}
