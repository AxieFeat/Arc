#include "../../main/cpp/transitionBatch.hpp"
#include <cassert>
#include <functional>
#include <stdexcept>
#include <vector>

namespace {
    enum class State { common, copySource, copyDest, unordered, sampled, present };
    struct Change {
        unsigned id;
        State before, after;
        bool operator==(const Change&) const = default;
    };
    struct Buffer {
        State state = State::copySource;
        std::uint64_t batch = 4;
    };

    struct Recorder {
        std::vector<std::vector<Change>> calls;
        void operator()(unsigned count, const Change* changes) {
            assert(count);
            calls.emplace_back(changes, changes + count);
        }
    };

    void computeDispatches() {
        std::array<Buffer, 8> buffers{};
        Recorder recorder;
        const auto dispatch = [&](std::uint64_t batch) {
            batchTransitions<Change, 8>([&](auto add) {
                for (unsigned i = 0; i < buffers.size(); ++i) {
                    auto& buffer = buffers[i];
                    trackBufferTransition(batch, buffer.batch, State::common, buffer.state, State::unordered, [&](auto before, auto after) {
                        add({i, before, after});
                    });
                }
            }, std::ref(recorder));
        };
        dispatch(4);
        assert(recorder.calls.size() == 1 && recorder.calls.front().size() == 8);
        for (unsigned i = 0; i < buffers.size(); ++i) assert((recorder.calls.front()[i] == Change{i, State::copySource, State::unordered}));
        for (unsigned i = 0; i < 1000; ++i) dispatch(4);
        assert(recorder.calls.size() == 1); // No transitions for already-bound UAVs, no empty native calls.

        buffers[3].state = State::sampled;
        buffers[6].state = State::copyDest;
        dispatch(4);
        assert((recorder.calls.back() == std::vector<Change>{{3, State::sampled, State::unordered}, {6, State::copyDest, State::unordered}}));
        dispatch(5);
        assert(recorder.calls.size() == 3 && recorder.calls.back().size() == 8);
        for (const auto& change : recorder.calls.back()) assert(change.before == State::common && change.after == State::unordered);
    }

    void mixedTextureAndBuffer() {
        State texture = State::sampled;
        Buffer buffer{State::copyDest, 1};
        Recorder recorder;
        const auto trace = [&](std::uint64_t batch) {
            batchTransitions<Change, 2>([&](auto add) {
                trackTransition(texture, State::unordered, [&](auto from, auto to) { add({0, from, to}); });
                trackBufferTransition(batch, buffer.batch, State::common, buffer.state, State::unordered, [&](auto from, auto to) {
                    add({1, from, to});
                });
            }, std::ref(recorder));
        };
        trace(1);
        trace(2);
        assert((recorder.calls[0] == std::vector<Change>{{0, State::sampled, State::unordered}, {1, State::copyDest, State::unordered}}));
        assert((recorder.calls[1] == std::vector<Change>{{1, State::common, State::unordered}})); // Ordinary textures do not decay.
    }

    void partialAndFullFlush() {
        Recorder recorder;
        State texture = State::present;
        try {
            batchTransitions<Change, 2>([&](auto add) {
                for (unsigned i = 0; i < 5; ++i) {
                    trackTransition(texture, i % 2 ? State::present : State::copyDest, [&](auto from, auto to) { add({i, from, to}); });
                }
                throw std::invalid_argument("next resource rejected");
            }, std::ref(recorder));
            assert(false);
        } catch (const std::invalid_argument&) { }
        assert(recorder.calls.size() == 3 && recorder.calls[0].size() == 2 && recorder.calls[1].size() == 2 && recorder.calls[2].size() == 1);
        assert(texture == State::copyDest && recorder.calls.back().back().after == texture);
        unsigned index = 0;
        for (const auto& group : recorder.calls) for (const auto& change : group) assert(change.id == index++);
    }
}

int main() {
    computeDispatches();
    mixedTextureAndBuffer();
    partialAndFullFlush();
}
