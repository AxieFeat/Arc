#include "../../main/cpp/readbackReady.hpp"
#include "../../main/cpp/readyBridge.hpp"
#include <array>
#include <cassert>
#include <cstring>
#include <limits>
#include <stdexcept>

using rayFeatureBridge::Status;

static void testFenceCompletion() {
    unsigned checks = 0;
    const auto removed = [&] {
        ++checks;
        throw std::runtime_error("device removed");
    };
    assert(!readbackReady(3, 4, removed));
    assert(readbackReady(4, 4, removed));
    assert(readbackReady(UINT64_MAX - 1, 4, removed));
    assert(checks == 0);

    std::int32_t output = -1;
    constexpr auto capacity = rayFeatureBridge::errorCapacity;
    std::array<char, capacity> error{};
    const auto query = [&](auto checkRemoval) {
        return readyBridge::query(1, &output, error.data(), capacity, [&](std::uint32_t) {
            return readbackReady(UINT64_MAX, 4, checkRemoval);
        });
    };
    assert(query(removed) == Status::failed);
    assert(checks == 1 && output == -1 && std::strcmp(error.data(), "device removed") == 0);
    assert(query([] {}) == Status::failed);
    assert(output == -1 && std::strcmp(error.data(), "D3D12 fence reported device removal") == 0);
}

int main() {
    constexpr auto capacity = rayFeatureBridge::errorCapacity;
    testFenceCompletion();
    constexpr std::int32_t sentinel = -1;
    std::int32_t output = sentinel;
    std::array<char, capacity + 1> error{};
    unsigned calls = 0;
    const auto ready = [&](std::uint32_t id) {
        ++calls;
        return id == std::numeric_limits<std::uint32_t>::max();
    };

    assert(readyBridge::query(1, nullptr, error.data(), capacity, ready) == Status::invalidArguments);
    assert(std::strcmp(error.data(), "Invalid D3D12 readiness arguments") == 0);
    assert(readyBridge::query(1, &output, nullptr, 1, ready) == Status::invalidArguments);
    assert(readyBridge::query(1, &output, error.data(), -1, ready) == Status::invalidArguments);
    assert(readyBridge::query(1, &output, error.data(), capacity + 1, ready) == Status::invalidArguments);
    assert(readyBridge::query(1, &output, reinterpret_cast<char*>(&output) + 1, 1, ready) == Status::invalidArguments);
    alignas(std::int32_t) char storage[sizeof(output) + 1]{};
    auto* unaligned = reinterpret_cast<std::int32_t*>(storage + 1);
    assert(readyBridge::query(1, unaligned, error.data(), capacity, ready) == Status::invalidArguments);
    assert(calls == 0 && output == sentinel);

    const auto failed = [](std::uint32_t) -> bool { throw std::runtime_error("failure"); };
    assert(readyBridge::query(1, &output, error.data(), 4, failed) == Status::failed);
    assert(output == sentinel && std::strcmp(error.data(), "fai") == 0);
    const auto unknown = [](std::uint32_t) -> bool { throw 1; };
    assert(readyBridge::query(1, &output, error.data(), capacity, unknown) == Status::failed);
    assert(output == sentinel && std::strcmp(error.data(), "Unknown D3D12 readiness failure") == 0);

    assert(readyBridge::query(1, &output, error.data(), capacity, ready) == Status::success);
    assert(output == 0 && error[0] == '\0' && calls == 1);
    assert(readyBridge::query(-1, &output, nullptr, 0, ready) == Status::success);
    assert(output == 1 && calls == 2);
}
