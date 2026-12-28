#pragma once

#include "rayFeatureBridge.hpp"

namespace readyBridge {
    // Match JNI's conversion to UINT. Only a successful query may publish a 0/1 result.
    template<class Ready>
    rayFeatureBridge::Status query(std::int32_t id, std::int32_t* output, char* error, std::int32_t capacity, Ready&& ready) noexcept {
        return rayFeatureBridge::query(output, error, capacity, [&]() -> std::int32_t {
            return ready(static_cast<std::uint32_t>(id)) ? 1 : 0;
        }, "Invalid D3D12 readiness arguments", "Unknown D3D12 readiness failure");
    }
}
