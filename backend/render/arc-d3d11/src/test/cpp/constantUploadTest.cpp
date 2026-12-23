#include "../../main/cpp/constantUpload.hpp"
#include <bit>
#include <cassert>
#include <stdexcept>

int main() {
    d3d11::ConstantUpload<48> buffer;
    std::array<std::uint32_t, 48> words{}, contents{};
    unsigned mapDiscard = 0, bindGraphics = 0, bindCompute = 0;
    const auto upload = [&] {
        buffer.update(std::bit_cast<std::array<float, 48>>(words), [&] { ++mapDiscard; contents = words; });
        assert(contents == words);
    };
    for (unsigned i = 0; i < 10000; ++i) {
        upload();
        ++bindGraphics;
        upload();
        ++bindCompute;
    }
    assert(mapDiscard == 1 && bindGraphics == 10000 && bindCompute == 10000);
    for (auto bits : {0x80000000u, 0x7fc00001u, 0x7fc00002u}) {
        words.back() = bits;
        upload();
        upload();
    }
    assert(mapDiscard == 4);
    words.front() = 0xff000003;
    try {
        buffer.update(words, [] { throw std::runtime_error("Map failed"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    words.front() = 0;
    upload();
    assert(mapDiscard == 5); // Recover even when the caller returns to the last successfully uploaded value.
    words.front() = 0xff000003;
    upload();
    assert(mapDiscard == 6);
}
