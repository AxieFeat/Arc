#pragma once

#include <cstdint>

// DXGI swap-chain size and ownership of Arc's offscreen presentation target are independent:
// ResizeBuffers can succeed even when allocating the new color/depth attachments fails.
struct SurfaceTarget {
    std::uint32_t width = 0, height = 0;

    template<class Targets, class Synchronize, class Resize, class Create>
    void ensureTarget(std::uint32_t w, std::uint32_t h, Targets& targets,
            Synchronize synchronize, Resize resize, Create create) {
        if (width != w || height != h) {
            synchronize();
            targets.erase(0);
            resize();
            width = w;
            height = h;
        }
        if (!targets.contains(0)) create();
    }
};
