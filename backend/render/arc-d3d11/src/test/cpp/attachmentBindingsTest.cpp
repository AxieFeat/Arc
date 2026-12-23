#include "../../main/cpp/attachmentBindings.hpp"
#include <cassert>
#include <vector>

struct Event {
    enum Type { sample, target } type;
    const void* color;
    const void* depth;
    bool operator==(const Event&) const = default;
};

int main() {
    d3d11::AttachmentBindings state;
    int a{}, b{}, depth{}, otherDepth{};
    std::vector<Event> log;
    const auto sample = [&](const void* input) {
        state.sample(input, [&] { log.push_back({Event::sample, input, nullptr}); });
    };
    const auto target = [&](const void* output, const void* depthView) {
        state.target(output, depthView, [&] { log.push_back({Event::sample, nullptr, nullptr}); },
            [&] { log.push_back({Event::target, output, depthView}); });
    };
    for (unsigned i = 0; i < 10000; ++i) {
        target(&a, &depth);
        sample(&b);
    }
    assert((log == std::vector<Event>{{Event::target, &a, &depth}, {Event::sample, &b, nullptr}}));
    log.clear();

    // A sampled texture becomes the next target, then the previous target is sampled.
    target(&b, &depth);
    sample(&a);
    assert((log == std::vector<Event>{
        {Event::sample, nullptr, nullptr}, {Event::target, &b, &depth}, {Event::sample, &a, nullptr}
    }));
    log.clear();
    target(&b, &otherDepth);
    target(&b, nullptr);
    try {
        sample(&b);
        assert(false);
    } catch (const std::invalid_argument&) { }
    assert((log == std::vector<Event>{{Event::target, &b, &otherDepth}, {Event::target, &b, nullptr}}));
    log.clear();

    // Present unbinds only the target. Clear unbinds both inputs and outputs, without spurious calls.
    target(nullptr, nullptr);
    sample(nullptr);
    target(nullptr, nullptr);
    sample(nullptr);
    assert((log == std::vector<Event>{{Event::target, nullptr, nullptr}, {Event::sample, nullptr, nullptr}}));
    log.clear();
    target(&a, &depth);
    sample(&b);
    state = {}; // ID3D11DeviceContext::ClearState during resize.
    target(&a, &depth);
    sample(&b);
    assert(log.size() == 4);
}
