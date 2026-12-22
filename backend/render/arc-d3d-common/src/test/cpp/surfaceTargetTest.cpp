#include "../../main/cpp/surfaceTarget.hpp"
#include <cassert>
#include <set>
#include <stdexcept>
#include <string>

int main() {
    SurfaceTarget surface;
    std::set<unsigned> targets{7}; // unrelated user-created render target
    std::string calls;
    char failure = 0;
    const auto operation = [&](char which) {
        calls += which;
        if (which == failure) throw std::runtime_error("injected failure");
    };
    const auto begin = [&](unsigned width, unsigned height) {
        calls.clear();
        try {
            surface.ensureTarget(width, height, targets, [&] { operation('W'); }, [&] {
                assert(!targets.contains(0));
                operation('R');
            }, [&] {
                assert(surface.width == width && surface.height == height);
                operation('C');
                assert(targets.emplace(0).second);
            });
            return true;
        } catch (const std::runtime_error&) { return false; }
    };

    assert(begin(32, 24) && calls == "WRC");
    assert(begin(32, 24) && calls.empty());
    failure = 'W';
    assert(!begin(64, 48) && calls == "W" && targets.contains(0));
    assert(begin(32, 24) && calls.empty());

    failure = 'R';
    assert(!begin(64, 48) && calls == "WR" && !targets.contains(0));
    assert(surface.width == 32 && surface.height == 24);
    assert(begin(32, 24) && calls == "C"); // old swap extent, discarded offscreen target

    failure = 'C';
    assert(!begin(64, 48) && calls == "WRC" && !targets.contains(0));
    assert(surface.width == 64 && surface.height == 48);
    failure = 0;
    assert(begin(64, 48) && calls == "C"); // retry attachment creation without another wait/ResizeBuffers
    assert(begin(64, 48) && calls.empty());
    assert(targets.contains(0) && targets.contains(7));
}
