#include "../../main/cpp/pipelineBindings.hpp"
#include <cassert>
#include <stdexcept>

int main() {
    int objects[12]{};
    int calls = 0, draws = 0, dispatches = 0, uavSets = 0;
    bool vertexBound = false, indexBound = false;
    d3d11::PipelineBindings bindings;
    const auto set = [&] { ++calls; };
    const auto inputs = [&](d3d11::VertexStreams streams, d3d11::IndexStream index) {
        bindings.vertices.bind(streams, [&] { vertexBound = streams.resources[0] != nullptr; set(); });
        bindings.indices.bind(index, [&] { indexBound = index.resource != nullptr; set(); });
    };
    d3d11::VertexStreams streams{{objects + 8, objects + 9}, {12, 4}, {8, 4}};
    d3d11::IndexStream index{objects + 10, 16, 2};
    std::array<int, 4> viewport{0, 0, 64, 32}, scissor{-1, 0, 63, 32};
    const auto draw = [&] {
        bindings.blend.bind(objects, set);
        bindings.depth.bind(objects + 1, set);
        bindings.raster.bind(objects + 2, set);
        bindings.viewport.bind(viewport, set);
        bindings.scissor.bind(scissor, set);
        bindings.layout.bind(objects + 3, set);
        bindings.topology.bind(4, set);
        inputs(streams, index);
        bindings.vertexShader.bind(objects + 4, set);
        bindings.pixelShader.bind(objects + 5, set);
        bindings.vertexConstants.bind(objects + 6, set);
        bindings.pixelConstants.bind(objects + 6, set);
        bindings.sampler.bind(objects + 7, set);
        assert(vertexBound && indexBound);
        ++draws;
    };
    const auto compute = [&] {
        inputs({}, {nullptr, 16, 0});
        bindings.computeShader.bind(objects + 11, set);
        bindings.computeConstants.bind(objects + 6, set);
        assert(!vertexBound && !indexBound); // Hazardous IA inputs were cleared before installing the UAVs.
        ++uavSets;
        ++dispatches;
        ++uavSets; // Always remove the writable views again, including on a state-cache hit.
    };
    for (int i = 0; i < 10000; ++i) draw();
    assert(calls == 14 && draws == 10000);
    for (int i = 0; i < 10000; ++i) compute();
    assert(calls == 18 && dispatches == 10000 && uavSets == 20000);
    draw();
    assert(calls == 20); // Both inputs rebound; independent graphics shaders/constants remained valid.

    ++streams.offsets[1];
    draw();
    ++streams.strides[0];
    draw();
    streams.resources[0] = objects + 11;
    draw();
    ++index.offset;
    draw();
    ++index.format;
    draw();
    index.resource = objects + 8;
    draw();
    --viewport[0]; ++scissor[3];
    draw();
    assert(calls == 28);
    try {
        bindings.sampler.bind(objects + 6, [] { throw std::runtime_error("setter failed"); });
        assert(false);
    } catch (const std::runtime_error&) { }
    draw();
    assert(calls == 28);
    bindings = {}; // ID3D11DeviceContext::ClearState during resize or shutdown.
    draw();
    assert(calls == 42);
}
