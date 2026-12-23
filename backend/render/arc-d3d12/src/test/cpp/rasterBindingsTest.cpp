#include "../../main/cpp/rasterBindings.hpp"
#include <array>
#include <cassert>

int main() {
    int color{}, renamed{}, depth{}, mesh{}, instances{}, indices{};
    RasterBindings state;
    unsigned setters = 0, copies = 0, compute = 0, prepares = 0;
    const auto set = [&] { ++setters; };
    const auto draw = [&] {
        ++prepares; // Resource transitions remain outside every binding cache.
        state.targets.bind({&color, &depth}, set);
        state.viewport.bind({0, 0, 100, 50}, set);
        state.scissor.bind({1, 2, 98, 48}, set);
        state.topology.bind(4, set);
        ++prepares;
        state.vertices[0].bind(InputView::buffer(&mesh, 2048, 24, 24), set);
        ++prepares;
        state.vertices[1].bind(InputView::buffer(&instances, 512, 16, 16), set);
        ++prepares;
        state.index.bind(InputView::indices(&indices, 128, 4, 2), set);
    };
    for (unsigned i = 0; i < 10000; ++i) {
        draw();
        if (i % 2 == 0) ++copies;
        else ++compute;
    }
    assert(setters == 7 && prepares == 40000 && copies == 5000 && compute == 5000);

    // CPU descriptor handles can be recycled. A different resource must always rebind.
    state.targets.bind({&renamed, &depth}, set);
    state.targets.bind({&renamed, nullptr}, set);
    state.targets.bind({&renamed, nullptr}, set);
    assert(setters == 9);
    state.viewport.bind({1, 0, 100, 50}, set);
    state.scissor.bind({1, 2, 99, 48}, set);
    state.topology.bind(2, set);
    assert(setters == 12);
    state.vertices[0].bind(InputView::buffer(&mesh, 2048, 48, 24), set);
    state.vertices[0].bind(InputView::buffer(&mesh, 2048, 48, 32), set);
    state.vertices[0].bind(InputView::buffer(&mesh, 1024, 48, 32), set);
    state.vertices[0].bind(InputView::buffer(&renamed, 1024, 48, 32), set);
    state.vertices[1].bind(InputView::buffer(&instances, 512, 16, 16), set);
    state.index.bind(InputView::indices(&indices, 128, 4, 4), set);
    assert(setters == 17);
    for (unsigned size : {0u, 1u, 3u, 8u}) {
        try {
            state.index.bind(InputView::indices(&indices, 4, 0, size), set);
            assert(false);
        } catch (const std::invalid_argument&) { }
    }
    for (unsigned offset : {1u, 3u, 6u}) {
        try {
            state.index.bind(InputView::indices(&indices, 4, offset, 2), set);
            assert(false);
        } catch (const std::invalid_argument&) { }
    }
    assert(setters == 17);
    state = {};
    draw();
    assert(setters == 24);
}
