#include "../../main/cpp/uploadBridge.hpp"
#include <array>
#include <cassert>
#include <cstring>
#include <limits>
#include <stdexcept>

using uploadBridge::Status;

constexpr auto capacity = rayFeatureBridge::errorCapacity;
constexpr auto maximum = std::numeric_limits<std::int32_t>::max();

static void testRanges() {
    assert(uploadBridge::validRange(8, false, 0, 8));
    assert(uploadBridge::validRange(8, false, 7, 1));
    assert(!uploadBridge::validRange(8, false, 8, 1));
    assert(!uploadBridge::validRange(8, false, 9, 1));
    assert(!uploadBridge::validRange(8, false, 1, 8));
    assert(!uploadBridge::validRange(8, false, 1, 0));
    assert(!uploadBridge::validRange(8, true, 0, 8));
    assert(!uploadBridge::validRange(8, false, UINT32_MAX, 8));
}

static void testBorrowedInput() {
    std::array<std::uint8_t, 8> source{0, 9, 17, 129, 255, 42, 3, 5};
    const auto prior = source;
    std::array<char, capacity + 1> error{};
    error.fill('#');
    unsigned calls = 0;
    const auto upload = [&](std::uint32_t id, std::uint32_t offset, const void* input, std::uint32_t size) {
        ++calls;
        assert(id == UINT32_MAX && offset == 3 && size == 5);
        assert(input == source.data() + 1);
        assert(std::memcmp(input, prior.data() + 1, size) == 0);
    };

    assert(uploadBridge::submit(-1, 3, source.data() + 1, 5, error.data(), capacity, upload) == Status::success);
    assert(calls == 1 && source == prior && error[0] == '\0' && error[capacity] == '#');
    assert(uploadBridge::submit(-1, 3, source.data() + 1, 5, nullptr, 0, upload) == Status::success);
    assert(calls == 2 && source == prior);
}

static void testInvalidArguments() {
    std::array<char, 16> input{};
    std::array<char, capacity + 1> error{};
    error.fill('#');
    unsigned calls = 0;
    const auto upload = [&](std::uint32_t, std::uint32_t, const void*, std::uint32_t) { ++calls; };

    assert(uploadBridge::submit(1, 0, nullptr, 1, error.data(), capacity, upload) == Status::invalidArguments);
    assert(std::strcmp(error.data(), "Invalid D3D12 upload arguments") == 0);
    assert(uploadBridge::submit(1, 0, input.data(), 0, error.data(), capacity, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, input.data(), -1, error.data(), capacity, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, -1, input.data(), 1, error.data(), capacity, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, maximum, input.data(), 1, error.data(), capacity, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, input.data(), 1, nullptr, 1, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, input.data(), 1, error.data(), -1, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, input.data(), 1, error.data(), capacity + 1, upload) == Status::invalidArguments);
    assert(calls == 0 && error[capacity] == '#');
}

static void testOverlap() {
    std::array<char, 32> shared{};
    shared.fill('x');
    const auto prior = shared;
    unsigned calls = 0;
    const auto upload = [&](std::uint32_t, std::uint32_t, const void*, std::uint32_t) { ++calls; };

    assert(uploadBridge::submit(1, 0, shared.data() + 4, 8, shared.data() + 5, 4, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, shared.data() + 4, 8, shared.data() + 2, 5, upload) == Status::invalidArguments);
    // Even an excessive diagnostic capacity which claims input bytes must be refused without touching storage.
    assert(uploadBridge::submit(1, 0, shared.data() + 20, 4, shared.data(), capacity + 1, upload) == Status::invalidArguments);
    assert(calls == 0 && shared == prior);

    // Touching endpoints are not overlapping spans.
    assert(uploadBridge::submit(1, 0, shared.data() + 4, 8, shared.data() + 12, 4, upload) == Status::success);
    assert(calls == 1 && shared[12] == '\0' && std::memcmp(shared.data() + 4, prior.data() + 4, 8) == 0);
}

static void testWrappedSpans() {
    // These intentionally impossible numeric addresses are never dereferenced by the wrapper or callback.
    constexpr auto top = std::numeric_limits<std::uintptr_t>::max();
    const auto* impossibleSource = reinterpret_cast<const void*>(top - 1);
    auto* impossibleError = reinterpret_cast<char*>(top - 1);
    std::array<char, 4> input{};
    std::array<char, capacity> error{};
    error.fill('#');
    const auto prior = error;
    unsigned calls = 0;
    const auto upload = [&](std::uint32_t, std::uint32_t, const void*, std::uint32_t) { ++calls; };

    assert(uploadBridge::submit(1, 0, impossibleSource, 4, error.data(), capacity, upload) == Status::invalidArguments);
    assert(uploadBridge::submit(1, 0, input.data(), 4, impossibleError, 4, upload) == Status::invalidArguments);
    assert(calls == 0 && error == prior);
}

static void testFailure() {
    std::array<char, 8> input{};
    std::array<char, capacity + 1> error{};
    error.fill('#');
    const auto failed = [](std::uint32_t, std::uint32_t, const void*, std::uint32_t) { throw std::runtime_error("upload failed"); };
    const auto unknown = [](std::uint32_t, std::uint32_t, const void*, std::uint32_t) { throw 1; };

    assert(uploadBridge::submit(1, 0, input.data(), 8, error.data(), capacity, failed) == Status::failed);
    assert(std::strcmp(error.data(), "upload failed") == 0 && error[capacity] == '#');
    assert(uploadBridge::submit(1, 0, input.data(), 8, error.data(), 4, failed) == Status::failed);
    assert(std::strcmp(error.data(), "upl") == 0);
    assert(uploadBridge::submit(1, 0, input.data(), 8, error.data(), capacity, unknown) == Status::failed);
    assert(std::strcmp(error.data(), "Unknown D3D12 upload failure") == 0 && error[capacity] == '#');
}

int main() {
    testRanges();
    testBorrowedInput();
    testInvalidArguments();
    testOverlap();
    testWrappedSpans();
    testFailure();
}
