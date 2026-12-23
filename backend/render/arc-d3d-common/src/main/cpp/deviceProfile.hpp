#pragma once

#include <memory>
#include <utility>

// A device belongs to its opener until both the native profile and the JVM result exist.
// A null JNI result may carry a pending Java exception; return it without replacing it.
template<class Device, class Encode>
auto publishDeviceProfile(std::unique_ptr<Device>& current, std::unique_ptr<Device> candidate, Encode encode) {
    const auto profile = candidate->profile();
    const auto result = encode(profile.c_str());
    if (result) current = std::move(candidate);
    return result;
}
