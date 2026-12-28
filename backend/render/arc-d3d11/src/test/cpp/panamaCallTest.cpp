#include "../../main/cpp/panamaCall.hpp"
#include "../../main/cpp/panamaDispatch.hpp"
#include <cassert>
#include <limits>
#include <stdexcept>
#include <string>

using namespace d3d11::panama;

static void testDispatch() {
    struct Slot {
        std::uint32_t buffer, start, words;
    };
    using Word = std::int32_t;
    constexpr auto maximum = std::numeric_limits<Word>::max();
    constexpr auto minimum = std::numeric_limits<Word>::min();
    const std::array<Word, 3> groups{1, 2, 65535};
    std::array<Word, 24> slots{minimum, 2, 3};
    slots.back() = 17;
    std::array<Word, 48> constants{minimum, 0x7fc01357};
    constants.back() = -1;
    ErrorState state;
    unsigned submissions = 0;
    const auto invoke = [&](auto counts, const Word* bindings, Word length, const Word* data, Word size) {
        return state.invoke([&] {
            dispatchPacket<Slot>(counts, bindings, length, data, size,
                [&](const auto& dimensions, std::span<const Slot> active, const auto& values) {
                    ++submissions;
                    assert(dimensions[0] == 1 && dimensions[1] == 2 && dimensions[2] == 65535);
                    assert(active.size() == std::size_t(length / 3));
                    assert(active.front().buffer == 0x80000000u && active.front().start == 2 && active.front().words == 3);
                    if (length == 24) assert(active.back().words == 17);
                    const auto bits = std::bit_cast<std::array<float, 48>>(values);
                    for (std::size_t index = 0; index < values.size(); ++index) {
                        assert(std::bit_cast<Word>(bits[index]) == (index < std::size_t(size) ? constants[index] : 0));
                    }
                });
        });
    };
    for (Word invalid : {minimum, -3, 0, 1, 4, 25, 27, maximum}) {
        assert(invoke(groups, slots.data(), invalid, nullptr, 0) == failure);
    }
    for (Word invalid : {minimum, -1, 49, maximum}) {
        assert(invoke(groups, slots.data(), 3, constants.data(), invalid) == failure);
    }
    for (std::size_t axis = 0; axis < groups.size(); ++axis) {
        auto counts = groups;
        for (Word invalid : {-1, 0, 65536, maximum}) {
            counts[axis] = invalid;
            assert(invoke(counts, slots.data(), 3, nullptr, 0) == failure);
        }
    }
    assert(invoke(groups, nullptr, 3, nullptr, 0) == failure);
    assert(invoke(groups, slots.data(), 3, nullptr, 1) == failure);
    assert(submissions == 0);
    assert(invoke(groups, slots.data(), 24, constants.data(), 48) == success);
    assert(invoke(groups, slots.data(), 3, constants.data(), 2) == success);
    assert(invoke(groups, slots.data(), 3, nullptr, 0) == success);
    assert(submissions == 3);
}

// Portable C++20 status, range and caller-owned output controls. No Windows SDK or device.
int main() {
    testDispatch();
    char destination[] = "prior";
    assert(!copyText(destination, 4, "long"));
    assert(std::string(destination) == "prior");
    assert(copyText(destination, 6, "exact"));
    assert(std::string(destination) == "exact");
    assert(!copyText(nullptr, 6, ""));
    assert(!copyText(destination, 0, ""));

    ErrorState state;
    char diagnostic[errorCapacity]{};
    int result = -1;
    assert(state.invoke([&] { result = 0; }) == success);
    assert(result == 0 && state.copy(diagnostic, errorCapacity) == success && !diagnostic[0]);

    assert(state.invoke([] { throw std::invalid_argument("Invalid range"); }) == failure);
    assert(state.copy(diagnostic, errorCapacity) == success && std::string(diagnostic) == "Invalid range");
    assert(state.copy(destination, 6) == failure && std::string(destination) == "exact");
    assert(state.invoke([] { throw 7; }) == failure);
    assert(state.copy(diagnostic, errorCapacity) == success && std::string(diagnostic) == "Unknown Direct3D 11 native failure");

    const std::string longMessage(std::size_t(errorCapacity) * 2, 'x');
    assert(state.invoke([&] { throw std::runtime_error(longMessage); }) == failure);
    assert(state.copy(diagnostic, errorCapacity) == success);
    assert(std::strlen(diagnostic) == std::size_t(errorCapacity) - 1);
    assert(state.invoke([] {}) == success);
    assert(state.copy(diagnostic, errorCapacity) == success && !diagnostic[0]);

    constexpr auto maximum = std::numeric_limits<std::int32_t>::max();
    assert(validRange(0, 0));
    assert(validRange(maximum, 0));
    assert(validRange(maximum - 1, 1));
    assert(!validRange(maximum, 1));
    assert(!validRange(-1, 0));
    assert(!validRange(0, -1));
}
