#pragma once

#include <array>
#include <cstddef>
#include <cstring>
#include <span>
#include <stdexcept>
#include <type_traits>

// The JNI bridge owns both scratch arrays on the call stack. Do not retain the returned span.
template<class Word, class Record, std::size_t Capacity, class Read>
std::span<const Record> readPacketRecords(std::array<Record, Capacity>& records, std::size_t length, Read read) {
    static_assert(sizeof(Word) == 4 && std::is_trivially_copyable_v<Record> && sizeof(Record) % sizeof(Word) == 0);
    constexpr auto stride = sizeof(Record) / sizeof(Word);
    if (length % stride || length > Capacity * stride) throw std::invalid_argument("Invalid native packet length");
    if (length) {
        // JNI accepts only an array of its actual primitive type, not a pointer spanning unrelated struct fields.
        std::array<Word, Capacity * stride> words;
        read(words.data(), length);
        std::memcpy(records.data(), words.data(), length * sizeof(Word));
    }
    return {records.data(), length / stride};
}
