#pragma once

#include <algorithm>
#include <cstddef>
#include <cstdint>
#include <cstring>
#include <limits>
#include <stdexcept>
#include <vector>

// The producer reads tightly packed top-to-bottom RGBA8 bytes. D3D12's upload heap is write-combined:
// never read from it to expand rows in place. Only padded layouts need a bounded CPU scratch block.
template<class Read>
void writeRgbaRows(std::uint8_t* destination, std::size_t pitch, std::size_t rowBytes, std::size_t rows, Read read) {
    if (!destination || !rowBytes || !rows || pitch < rowBytes || pitch > std::numeric_limits<std::size_t>::max() / rows) {
        throw std::invalid_argument("Invalid RGBA upload layout");
    }
    if (pitch == rowBytes || rows == 1) {
        read(0, rowBytes * rows, destination);
        return;
    }

    constexpr std::size_t scratchBytes = 64 * 1024;
    const auto batchRows = std::min(rows, scratchBytes / rowBytes);
    if (batchRows <= 1) {
        for (std::size_t row = 0; row < rows; ++row) read(row * rowBytes, rowBytes, destination + row * pitch);
        return;
    }

    std::vector<std::uint8_t> batch(rowBytes * batchRows);
    for (std::size_t first = 0; first < rows;) {
        const auto count = std::min(batchRows, rows - first);
        read(first * rowBytes, count * rowBytes, batch.data());
        for (std::size_t i = 0; i < count; ++i) {
            std::memcpy(destination + (first + i) * pitch, batch.data() + i * rowBytes, rowBytes);
        }
        first += count;
    }
}

// Deliver tightly packed top-to-bottom RGBA8 bytes from a mapped readback. A tight source is passed
// directly to the consumer; a padded source never needs a second full-size native image.
template<class Write>
void readRgbaRows(const std::uint8_t* source, std::size_t pitch, std::size_t rowBytes, std::size_t rows, Write write) {
    if (!source || !rowBytes || !rows || pitch < rowBytes || pitch > std::numeric_limits<std::size_t>::max() / rows) {
        throw std::invalid_argument("Invalid RGBA readback layout");
    }
    if (pitch == rowBytes || rows == 1) {
        write(0, rowBytes * rows, source);
        return;
    }
    constexpr std::size_t scratchBytes = 64 * 1024;
    const auto batchRows = std::min(rows, scratchBytes / rowBytes);
    if (batchRows <= 1) {
        for (std::size_t row = 0; row < rows; ++row) write(row * rowBytes, rowBytes, source + row * pitch);
        return;
    }

    std::vector<std::uint8_t> batch(rowBytes * batchRows);
    for (std::size_t first = 0; first < rows;) {
        const auto count = std::min(batchRows, rows - first);
        for (std::size_t row = 0; row < count; ++row) {
            std::memcpy(batch.data() + row * rowBytes, source + (first + row) * pitch, rowBytes);
        }
        write(first * rowBytes, count * rowBytes, batch.data());
        first += count;
    }
}
