#include "../../main/cpp/rgbaRows.hpp"
#include <cassert>

// Runs on any C++20 host; records the same byte-range reads issued to the JVM.
namespace {
    void check(std::size_t rowBytes, std::size_t rows, std::size_t pitch, unsigned calls, bool direct) {
        constexpr std::size_t guard = 29;
        constexpr std::uint8_t sentinel = 0xcc;
        std::vector<std::uint8_t> source(rowBytes * rows), target(guard + pitch * rows + guard, sentinel);
        for (std::size_t i = 0; i < source.size(); ++i) source[i] = std::uint8_t((i * 13 + i / 97) % 251);
        auto* start = target.data() + guard;
        const auto address = reinterpret_cast<std::uintptr_t>(start);
        std::size_t next = 0;
        unsigned reads = 0;
        writeRgbaRows(start, pitch, rowBytes, rows, [&](std::size_t offset, std::size_t bytes, std::uint8_t* output) {
            assert(offset == next && bytes && bytes <= source.size() - offset);
            const auto buffer = reinterpret_cast<std::uintptr_t>(output);
            assert((buffer >= address && buffer < address + rows * pitch) == direct);
            assert(direct || bytes <= 64 * 1024);
            std::memcpy(output, source.data() + offset, bytes);
            next += bytes;
            ++reads;
        });
        assert(next == source.size() && reads == calls);
        const auto untouched = [=](std::uint8_t value) { return value == sentinel; };
        assert(std::all_of(target.data(), start, untouched));
        for (std::size_t row = 0; row < rows; ++row) {
            const auto offset = row * rowBytes;
            assert(std::equal(source.begin() + offset, source.begin() + offset + rowBytes, start + row * pitch));
            assert(std::all_of(start + row * pitch + rowBytes, start + (row + 1) * pitch, untouched));
        }
        assert(std::all_of(start + rows * pitch, target.data() + target.size(), untouched));
    }
}

int main() {
    check(4096, 1024, 4096, 1, true);      // 4 MiB texture: one direct read, no intermediate native image
    check(4, 1, 256, 1, true);             // the last row need not be padded by the producer
    check(260, 523, 512, 3, false);        // batches of 252, 252 and 19 rows; leave each row's padding alone
    check(32772, 3, 33024, 3, true);       // large padded rows go straight to their destination

    std::uint8_t dummy{};
    const auto unexpected = [](auto, auto, auto*) { assert(false); };
    for (auto pitch : {std::size_t(0), std::size_t(3), std::numeric_limits<std::size_t>::max()}) {
        try {
            writeRgbaRows(&dummy, pitch, 4, 2, unexpected);
            return 1;
        } catch (const std::invalid_argument&) { }
    }
    unsigned reads = 0;
    std::vector<std::uint8_t> target(512 * 600);
    try {
        writeRgbaRows(target.data(), 512, 260, 600, [&](auto, auto, auto*) {
            if (++reads == 2) throw std::runtime_error("producer failed");
        });
        return 1;
    } catch (const std::runtime_error&) { }
    assert(reads == 2);
}
