#pragma once

#include <array>
#include <cstdint>
#include <cstring>
#include <exception>
#include <limits>
#include <string_view>

namespace d3d11::panama {
    constexpr std::int32_t abiVersion = 1;
    constexpr std::int32_t success = 0;
    constexpr std::int32_t failure = 1;
    constexpr std::int32_t errorCapacity = 1024;
    constexpr std::int32_t profileCapacity = 1024;

    // The FFM caller supplies the destination. A too-small destination stays untouched.
    inline bool copyText(char* destination, std::int32_t capacity, std::string_view text) noexcept {
        if (!destination || capacity <= 0 || text.size() >= std::size_t(capacity)) return false;
        if (!text.empty()) std::memcpy(destination, text.data(), text.size());
        destination[text.size()] = '\0';
        return true;
    }

    inline constexpr bool validRange(std::int32_t offset, std::int32_t size) noexcept {
        return offset >= 0 && size >= 0 && offset <= std::numeric_limits<std::int32_t>::max() - size;
    }

    // One instance per native render thread. Never return the address of this buffer across FFM.
    class ErrorState {
        std::array<char, errorCapacity> message{};

        void record(const char* text) noexcept {
            std::size_t index = 0;
            if (text) {
                for (; index + 1 < message.size() && text[index]; ++index) {
                    message[index] = text[index];
                }
            }
            message[index] = '\0';
        }

    public:
        template<class Call>
        std::int32_t invoke(Call call) noexcept {
            message[0] = '\0';
            try {
                call();
                return success;
            } catch (const std::exception& cause) {
                record(cause.what());
            } catch (...) {
                record("Unknown Direct3D 11 native failure");
            }
            return failure;
        }

        // Reading the diagnostic must not clear, replace or allocate it.
        std::int32_t copy(char* destination, std::int32_t capacity) const noexcept {
            return copyText(destination, capacity, message.data()) ? success : failure;
        }
    };
}
