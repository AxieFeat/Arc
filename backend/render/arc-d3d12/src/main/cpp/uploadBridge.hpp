#pragma once

#include "rayFeatureBridge.hpp"
#include <limits>

namespace uploadBridge {

using rayFeatureBridge::Status;

// A declared half-open range must have a representable endpoint; never dereference an impossible span.
inline bool wraps(const void* pointer, std::int32_t count) noexcept {
    if (!pointer || count <= 0) return false;
    const auto address = reinterpret_cast<std::uintptr_t>(pointer);
    return static_cast<std::uintptr_t>(count) > std::numeric_limits<std::uintptr_t>::max() - address;
}

// Compare the declared spans without adding machine addresses or allowing diagnostics to overwrite the input.
inline bool overlaps(const void* input, std::int32_t size, const char* error, std::int32_t capacity) noexcept {
    if (!input || size <= 0 || !error || capacity <= 0) return false;
    const auto source = reinterpret_cast<std::uintptr_t>(input);
    const auto text = reinterpret_cast<std::uintptr_t>(error);
    return source <= text ? text - source < static_cast<std::uintptr_t>(size)
        : source - text < static_cast<std::uintptr_t>(capacity);
}

inline bool validRange(std::uint32_t allocation, bool readback, std::uint32_t offset, std::uint32_t size) noexcept {
    return !readback && size > 0 && offset <= allocation && size <= allocation - offset;
}

// Synchronous borrowed input, not a GPU upload allocation. The operation must consume the bytes before it returns.
template<class Upload>
Status submit(std::int32_t id, std::int32_t offset, const void* input, std::int32_t size,
        char* error, std::int32_t capacity, Upload&& operation) noexcept {
    constexpr auto maximum = std::numeric_limits<std::int32_t>::max();
    constexpr auto errorCapacity = rayFeatureBridge::errorCapacity;
    constexpr auto invalid = "Invalid D3D12 upload arguments";
    if (wraps(input, size) || wraps(error, capacity) || overlaps(input, size, error, capacity)) return Status::invalidArguments;
    if (error && capacity > 0) error[0] = '\0';
    if (!input || size <= 0 || offset < 0 || offset > maximum - size || capacity < 0 ||
            capacity > errorCapacity || (capacity > 0 && !error)) {
        rayFeatureBridge::writeError(error, capacity, invalid);
        return Status::invalidArguments;
    }

    try {
        operation(static_cast<std::uint32_t>(id), static_cast<std::uint32_t>(offset), input, static_cast<std::uint32_t>(size));
        return Status::success;
    } catch (const std::exception& failure) {
        rayFeatureBridge::writeError(error, capacity, failure.what());
    } catch (...) {
        rayFeatureBridge::writeError(error, capacity, "Unknown D3D12 upload failure");
    }
    return Status::failed;
}

}
