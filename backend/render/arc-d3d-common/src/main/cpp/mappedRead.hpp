#pragma once

// The map already succeeded. Unmap exactly once even if allocation, packing or delivery fails.
template<class Unmap, class Read>
auto readThenUnmap(Unmap unmap, Read read) {
    struct Guard {
        Unmap& finish;
        ~Guard() noexcept { finish(); }
    } guard{unmap};
    return read();
}
