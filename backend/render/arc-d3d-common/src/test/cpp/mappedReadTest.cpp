#include "../../main/cpp/mappedRead.hpp"
#include "../../main/cpp/rgbaRows.hpp"
#include <cassert>
#include <new>

int main() {
    static_assert(validReadbackDestination(8, 2, 4));
    static_assert(validReadbackDestination(8, 8, 0));
    static_assert(!validReadbackDestination(8, 9, 0));
    static_assert(!validReadbackDestination(8, -1, 1));
    static_assert(!validReadbackDestination(8, 1, -1));
    static_assert(!validReadbackDestination(8, 2, std::numeric_limits<std::int32_t>::max()));
    static_assert(!validReadbackDestination(std::numeric_limits<std::int32_t>::max(),
        std::numeric_limits<std::int32_t>::max(), 1));

    unsigned unmaps = 0;
    const auto done = [&] { ++unmaps; };
    assert(readThenUnmap(done, [&] { assert(unmaps == 0); return 42; }) == 42 && unmaps == 1);
    try {
        readThenUnmap(done, []() -> unsigned { throw std::bad_alloc(); });
        assert(false);
    } catch (const std::bad_alloc&) { }
    assert(unmaps == 2);
    readThenUnmap(done, [&] { assert(unmaps == 2); });
    assert(unmaps == 3);

    for (const std::size_t row : {std::size_t(28), std::size_t(4096), std::size_t(81000)}) {
        for (const std::size_t pad : {0, 4}) {
            const std::size_t pitch = row + pad, height = 37;
            std::vector<std::uint8_t> source(height * pitch, 0xee);
            std::vector<std::uint8_t> result(height * row);
            for (std::size_t y = 0; y < height; ++y) {
                for (std::size_t x = 0; x < row; ++x) source[y * pitch + x] = std::uint8_t(x * 13 + y * 29);
            }
            unsigned writes = 0;
            readRgbaRows(source.data(), pitch, row, height, [&](std::size_t offset, std::size_t bytes, const std::uint8_t* rows) {
                ++writes;
                if (!pad) assert(rows == source.data());
                else if (row > 65536) assert(rows == source.data() + offset / row * pitch);
                else assert(bytes <= 65536);
                std::memcpy(result.data() + offset, rows, bytes);
            });
            assert(pad || writes == 1);
            for (std::size_t y = 0; y < height; ++y) assert(std::memcmp(result.data() + y * row, source.data() + y * pitch, row) == 0);
        }
    }

    std::uint8_t pixel[4]{};
    unsigned writes = 0;
    const auto write = [&](std::size_t, std::size_t, const std::uint8_t*) { ++writes; };
    for (const auto pitch : {std::size_t(3), std::numeric_limits<std::size_t>::max()}) {
        try {
            readThenUnmap(done, [&] { readRgbaRows(pixel, pitch, 4, 2, write); });
            assert(false);
        } catch (const std::invalid_argument&) { }
    }
    assert(writes == 0 && unmaps == 5);
}
