#pragma once

#include <cstddef>
#include <cstdint>
#include <deque>
#include <limits>
#include <optional>
#include <stdexcept>

// An upload arena belongs to one command batch. Resource mappings and slices stay valid until
// recycleAfterFence(); keep just the primary page between batches instead of retaining peak demand.
template<class Page, std::uint32_t PageSize = 2 * 1024 * 1024>
class UploadPages {
    static_assert(PageSize > 0);
    static constexpr auto primaryIndex = std::numeric_limits<std::size_t>::max();

    std::optional<Page> primary;
    std::deque<Page> overflow;
    std::size_t current = primaryIndex;
    std::uint32_t used = 0;

public:
    struct Slice {
        Page& page;
        std::uint32_t offset;
    };

    template<class Create>
    Slice reserve(std::uint32_t bytes, std::uint32_t alignment, Create create) {
        if (!bytes || !alignment || (alignment & (alignment - 1)) || alignment > PageSize) {
            throw std::invalid_argument("Invalid upload size or alignment");
        }
        // A dedicated upload must not displace or consume the remaining space of the active page.
        if (bytes > PageSize) return {overflow.emplace_back(create(bytes)), 0};

        const std::uint64_t mask = alignment - 1;
        const auto offset = (std::uint64_t(used) + mask) & ~mask;
        if (offset + bytes > PageSize) {
            auto& next = overflow.emplace_back(create(PageSize));
            current = overflow.size() - 1;
            used = bytes;
            return {next, 0};
        }

        if (!primary) primary.emplace(create(PageSize));
        used = std::uint32_t(offset) + bytes;
        return {current == primaryIndex ? *primary : overflow[current], std::uint32_t(offset)};
    }

    void recycleAfterFence() {
        overflow.clear();
        current = primaryIndex;
        used = 0;
    }
};
