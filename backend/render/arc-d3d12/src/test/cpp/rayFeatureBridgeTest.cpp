#include "../../main/cpp/rayFeatureBridge.hpp"
#include <array>
#include <cassert>
#include <cstring>
#include <optional>
#include <stdexcept>
#include <thread>

using rayFeatureBridge::Status;

namespace {
    // Portable fixture only. Production is bound to the existing D3D12 module's actual gpu()/current.
    thread_local std::optional<std::int32_t> current;

    std::int32_t ownerFeatures() {
        if (!current) throw std::runtime_error("No active Direct3D device on this thread");
        return *current;
    }
}

int main() {
    constexpr std::int32_t unchanged = -42;
    std::int32_t output = unchanged;
    std::array<char, rayFeatureBridge::errorCapacity> error{};
    const auto call = [&] { return rayFeatureBridge::query(&output, error.data(), error.size(), ownerFeatures); };

    assert(call() == Status::failed && output == unchanged);
    assert(std::strcmp(error.data(), "No active Direct3D device on this thread") == 0);
    for (std::int32_t flags : {0, 1, 2, 3}) {
        current = flags;
        assert(call() == Status::success && output == flags && error[0] == '\0');
    }

    std::thread foreign([] {
        std::int32_t other = unchanged;
        std::array<char, rayFeatureBridge::errorCapacity> text{};
        assert(rayFeatureBridge::query(&other, text.data(), text.size(), ownerFeatures) == Status::failed);
        assert(other == unchanged && std::strcmp(text.data(), "No active Direct3D device on this thread") == 0);
    });
    foreign.join();
    assert(call() == Status::success && output == 3);

    current.reset();
    output = unchanged;
    assert(call() == Status::failed && output == unchanged);
    current = 0;
    assert(call() == Status::success && output == 0);

    const auto never = []() -> std::int32_t { assert(false); return 0; };
    output = unchanged;
    assert(rayFeatureBridge::query(nullptr, error.data(), error.size(), never) == Status::invalidArguments);
    assert(std::strcmp(error.data(), "Invalid D3D12 ray feature arguments") == 0);
    assert(rayFeatureBridge::query(&output, nullptr, 1, never) == Status::invalidArguments && output == unchanged);
    assert(rayFeatureBridge::query(&output, error.data(), -1, never) == Status::invalidArguments && output == unchanged);
    assert(rayFeatureBridge::query(&output, error.data(), rayFeatureBridge::errorCapacity + 1, never) == Status::invalidArguments);
    assert(output == unchanged && std::strcmp(error.data(), "Invalid D3D12 ray feature arguments") == 0);
    alignas(std::int32_t) std::array<char, sizeof(std::int32_t) + 1> unaligned{};
    auto* invalidOutput = reinterpret_cast<std::int32_t*>(unaligned.data() + 1);
    assert(rayFeatureBridge::query(invalidOutput, error.data(), error.size(), never) == Status::invalidArguments);
    assert(rayFeatureBridge::query(&output, reinterpret_cast<char*>(&output), sizeof(output), never) == Status::invalidArguments);
    assert(output == unchanged);

    std::array<char, 5> small{ 'x', 'x', 'x', 'x', 'x' };
    const auto thrown = []() -> std::int32_t { throw std::runtime_error("failure"); };
    assert(rayFeatureBridge::query(&output, small.data(), small.size(), thrown) == Status::failed);
    assert(output == unchanged && std::strcmp(small.data(), "fail") == 0);
    assert(rayFeatureBridge::query(&output, small.data(), 1, thrown) == Status::failed && small[0] == '\0');
    const auto unknown = []() -> std::int32_t { throw 7; };
    assert(rayFeatureBridge::query(&output, error.data(), error.size(), unknown) == Status::failed);
    assert(output == unchanged && std::strcmp(error.data(), "Unknown D3D12 ray feature failure") == 0);
    assert(rayFeatureBridge::query(&output, nullptr, 0, ownerFeatures) == Status::success && output == 0);
    small[0] = 'x';
    assert(rayFeatureBridge::query(&output, small.data(), 0, ownerFeatures) == Status::success && small[0] == 'x');
}
