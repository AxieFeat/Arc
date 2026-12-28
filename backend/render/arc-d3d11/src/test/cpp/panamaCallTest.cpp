#include "../../main/cpp/panamaCall.hpp"
#include <cassert>
#include <limits>
#include <stdexcept>
#include <string>

using namespace d3d11::panama;

// Portable C++20 status, range and caller-owned output controls. No Windows SDK or device.
int main() {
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
