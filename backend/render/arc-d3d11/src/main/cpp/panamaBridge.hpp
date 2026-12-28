#pragma once

// Included only in the D3D11 translation unit, after bridge.hpp.
// Use the exact same native thread-local device as the retained JNI calls.
#include "panamaDispatch.hpp"
#include "panamaCall.hpp"

#include <cstdint>
#include <cstring>

static_assert(sizeof(HWND) == 8 && sizeof(float) == 4 && sizeof(UINT) == 4);
static_assert(sizeof(std::uintptr_t) == sizeof(std::uint64_t));

namespace {
    thread_local d3d11::panama::ErrorState panamaError;

    bool panamaBoolean(std::int32_t value) {
        require(value == 0 || value == 1, "Invalid native boolean");
        return value != 0;
    }

    void panamaBufferRange(Device& device, std::int32_t id, std::int32_t offset, std::int32_t size) {
        require(d3d11::panama::validRange(offset, size), "Invalid buffer range");
        D3D11_BUFFER_DESC description{};
        device.buffers.at(UINT(id)).resource->GetDesc(&description);
        require(UINT(size) <= description.ByteWidth && UINT(offset) <= description.ByteWidth - UINT(size),
            "Buffer range exceeds allocation");
    }
}

// Windows x64 C ABI: 32-bit integers, 32-bit floats, 64-bit HWND bits and explicit borrowed pointers.
// Code 0 is success, code 1 is failure; a failing call's diagnostic is available on this same thread.
#define ARC_D3D11_CALL(name) extern "C" __declspec(dllexport) std::int32_t arc_d3d11_##name

ARC_D3D11_CALL(panama_abi)() noexcept {
    return d3d11::panama::abiVersion;
}

ARC_D3D11_CALL(last_error)(char* destination, std::int32_t capacity) noexcept {
    return panamaError.copy(destination, capacity);
}

ARC_D3D11_CALL(open)(std::uint64_t hwnd, std::int32_t debug, std::int32_t limit,
        char* profile, std::int32_t capacity) noexcept {
    return panamaError.invoke([&] {
        require(!current, "A Direct3D device is already active");
        require(profile && capacity >= d3d11::panama::profileCapacity, "Invalid device profile destination");
        auto candidate = std::make_unique<Device>(reinterpret_cast<HWND>(std::uintptr_t(hwnd)), panamaBoolean(debug), limit);
        publishDeviceProfile(current, std::move(candidate), [&](const char* description) {
            require(d3d11::panama::copyText(profile, capacity, description), "Device profile exceeds destination capacity");
            return true;
        });
    });
}

ARC_D3D11_CALL(close)() noexcept {
    return panamaError.invoke([] {
        auto device = std::move(current);
        if (device) device->close();
    });
}

ARC_D3D11_CALL(downlevel)(std::int32_t* result) noexcept {
    return panamaError.invoke([&] {
        require(result != nullptr, "Missing feature-level destination");
        *result = gpu().downlevel() ? 1 : 0;
    });
}

ARC_D3D11_CALL(begin)(std::int32_t width, std::int32_t height) noexcept {
    return panamaError.invoke([&] {
        require(width > 0 && height > 0, "Empty surface");
        gpu().begin(UINT(width), UINT(height));
    });
}

ARC_D3D11_CALL(present)(std::int32_t vsync) noexcept {
    return panamaError.invoke([&] { gpu().present(panamaBoolean(vsync)); });
}

ARC_D3D11_CALL(clear)(std::int32_t target, std::int32_t flags, float red, float green, float blue, float alpha) noexcept {
    return panamaError.invoke([&] {
        const float color[] = {red, green, blue, alpha};
        gpu().clear(UINT(target), UINT(flags), color);
    });
}

ARC_D3D11_CALL(buffer)(std::int32_t id, std::int32_t size, std::int32_t flags) noexcept {
    return panamaError.invoke([&] {
        require(size > 0, "Invalid buffer size");
        gpu().buffer(UINT(id), UINT(size), UINT(flags));
    });
}

ARC_D3D11_CALL(write)(std::int32_t id, std::int32_t offset, const void* data, std::int32_t size) noexcept {
    return panamaError.invoke([&] {
        require(data && size > 0, "Expected direct buffer");
        auto& device = gpu();
        panamaBufferRange(device, id, offset, size);
        // UpdateSubresource has consumed the CPU source when this call returns.
        device.write(UINT(id), UINT(offset), data, UINT(size));
    });
}

ARC_D3D11_CALL(copy)(std::int32_t source, std::int32_t destination, std::int32_t size,
        std::int32_t from, std::int32_t to) noexcept {
    return panamaError.invoke([&] {
        auto& device = gpu();
        panamaBufferRange(device, source, from, size);
        panamaBufferRange(device, destination, to, size);
        device.copy(UINT(source), UINT(destination), UINT(size), UINT(from), UINT(to));
    });
}

ARC_D3D11_CALL(ready)(std::int32_t id, std::int32_t* result) noexcept {
    return panamaError.invoke([&] {
        require(result != nullptr, "Missing buffer readiness destination");
        *result = gpu().ready(UINT(id)) ? 1 : 0;
    });
}

ARC_D3D11_CALL(read)(std::int32_t id, std::int32_t offset, void* destination,
        std::int32_t capacity, std::int32_t size) noexcept {
    return panamaError.invoke([&] {
        require(d3d11::panama::validRange(offset, size) && capacity >= size && (!size || destination),
            "Invalid destination or source range");
        gpu().read(UINT(id), UINT(offset), UINT(size), [&](const BYTE* source, UINT length) {
            require(length == UINT(size), "Unexpected readback size");
            // Copy while mapped. Device::read unmaps before returning, even on failure.
            if (length) std::memcpy(destination, source, length);
            return length;
        });
    });
}

ARC_D3D11_CALL(dispatch_v1)(std::int32_t id, std::int32_t groupsX, std::int32_t groupsY, std::int32_t groupsZ,
        const std::int32_t* slots, std::int32_t slotWords, const std::int32_t* constants, std::int32_t constantWords) noexcept {
    return panamaError.invoke([&] {
        d3d11::panama::dispatchPacket<Storage>({groupsX, groupsY, groupsZ}, slots, slotWords, constants, constantWords,
            [&](const auto& groups, std::span<const Storage> active, const auto& values) {
                gpu().dispatch(UINT(id), groups.data(), active, std::bit_cast<Constants>(values));
            });
    });
}

ARC_D3D11_CALL(release)(std::int32_t id) noexcept {
    return panamaError.invoke([&] { gpu().release(UINT(id)); });
}

#undef ARC_D3D11_CALL
