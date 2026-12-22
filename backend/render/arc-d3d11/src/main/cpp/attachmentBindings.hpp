#pragma once

#include <stdexcept>

namespace d3d11 {
    // The private immediate context exposes only one full-resource RTV/DSV, and PS SRV slot zero.
    // The context retains bound views (and their allocations), preventing pointer reuse while bound.
    class AttachmentBindings {
        const void* color = nullptr;
        const void* depth = nullptr;
        const void* sampled = nullptr;

    public:
        template<class ClearSample, class SetOutput>
        void target(const void* image, const void* depthView, ClearSample clearSample, SetOutput setOutput) {
            if (image && image == sampled) {
                clearSample();
                sampled = nullptr;
            }
            if (color == image && depth == depthView) return;
            setOutput();
            color = image;
            depth = depthView;
        }

        template<class SetSample>
        void sample(const void* image, SetSample setSample) {
            if (image && image == color) throw std::invalid_argument("Render target cannot also be sampled");
            if (image == sampled) return;
            setSample();
            sampled = image;
        }
    };
}
