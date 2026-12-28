#pragma once

#include <cstdint>
#include <exception>

namespace rayFeatureBridge {

constexpr std::int32_t errorCapacity = 256;

enum class Status : std::int32_t {
    success = 0,
    invalidArguments = 1,
    failed = 2,
};

inline bool overlaps(const std::int32_t* output, const char* error, std::int32_t capacity) noexcept {
    if (!output || !error || capacity <= 0) return false;
    const auto value = reinterpret_cast<std::uintptr_t>(output);
    const auto text = reinterpret_cast<std::uintptr_t>(error);
    return value <= text ? text - value < sizeof(*output) : value - text < static_cast<std::uintptr_t>(capacity);
}

inline void writeError(char* destination, std::int32_t capacity, const char* text) noexcept {
    if (!destination || capacity <= 0) return;
    const auto limit = capacity < errorCapacity ? capacity : errorCapacity;
    if (!text) text = "Unknown D3D12 ray feature failure";
    std::int32_t length = 0;
    while (length < limit - 1 && text[length] != '\0') {
        destination[length] = text[length];
        ++length;
    }
    destination[length] = '\0';
}

// Output and error are distinct caller-owned buffers. Do not retain either pointer.
template<class Query>
Status query(std::int32_t* output, char* error, std::int32_t capacity, Query&& features) noexcept {
    // An overlapping request cannot preserve the output and write a diagnostic at the same time.
    const auto writable = capacity < errorCapacity ? capacity : errorCapacity;
    if (overlaps(output, error, writable)) return Status::invalidArguments;
    if (error && capacity > 0) error[0] = '\0';
    if (!output || reinterpret_cast<std::uintptr_t>(output) % alignof(std::int32_t) != 0
            || capacity < 0 || capacity > errorCapacity || (capacity > 0 && !error)) {
        writeError(error, capacity, "Invalid D3D12 ray feature arguments");
        return Status::invalidArguments;
    }

    try {
        const auto value = features();
        *output = value;
        return Status::success;
    } catch (const std::exception& failure) {
        writeError(error, capacity, failure.what());
    } catch (...) {
        writeError(error, capacity, "Unknown D3D12 ray feature failure");
    }
    return Status::failed;
}

}
