#include "../../main/cpp/deviceProfile.hpp"
#include <cassert>
#include <stdexcept>
#include <string>

struct Device {
    static inline int live = 0;
    bool fail;
    explicit Device(bool fail = false) : fail(fail) { ++live; }
    ~Device() { --live; }
    std::string profile() const {
        if (fail) throw std::runtime_error("driver information");
        return "adapter";
    }
};

int main() {
    std::unique_ptr<Device> current;
    int encoded = 0;
    const auto encode = [&](const char* text) -> int* {
        assert(!current && Device::live == 1 && std::string(text) == "adapter");
        return &encoded;
    };
    try {
        publishDeviceProfile(current, std::make_unique<Device>(true), encode);
        assert(false);
    } catch (const std::runtime_error&) { }
    assert(!current && Device::live == 0);

    const auto missing = publishDeviceProfile(current, std::make_unique<Device>(), [](const char*) -> int* { return nullptr; });
    assert(!missing && !current && Device::live == 0);
    const auto profile = publishDeviceProfile(current, std::make_unique<Device>(), encode);
    assert(profile == &encoded && current && Device::live == 1);
    current.reset();
    assert(Device::live == 0);
}
