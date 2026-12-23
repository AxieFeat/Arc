#include "../../main/cpp/retirement.hpp"
#include <cassert>
#include <map>
#include <memory>
#include <stdexcept>
#include <vector>

namespace {
    // Models ComPtr's non-throwing AddRef plus a registry and a fence-owned vector that can fail to grow.
    struct Object : std::enable_shared_from_this<Object> { };
    using Owner = std::shared_ptr<Object>;
    using Registry = std::map<unsigned, std::vector<Owner>>;

    struct Queue {
        std::vector<Owner> owners;
        int remaining = -1;

        std::size_t size() const { return owners.size(); }
        void pop_back() { owners.pop_back(); }
        void emplace_back(Object* resource) {
            if (remaining == 0) throw std::bad_alloc();
            if (remaining > 0) --remaining;
            owners.emplace_back(resource->shared_from_this());
        }
    };

    void releaseIsAtomic() {
        Registry registry{{7, {std::make_shared<Object>(), nullptr, std::make_shared<Object>()}}};
        std::weak_ptr<Object> color = registry.at(7)[0], depth = registry.at(7)[2];
        Queue queue{{std::make_shared<Object>()}};
        const auto older = queue.owners[0].get();
        unsigned queries = 0;
        const auto pending = [&] { ++queries; return &queue; };
        const auto collect = [](const auto& group, auto keep) { for (const auto& member : group) keep(member.get()); };
        for (auto failAfter : {0, 1}) {
            queue.remaining = failAfter;
            try {
                releaseAfterFence(registry, 7U, pending, collect);
                assert(false);
            } catch (const std::bad_alloc&) { }
            assert(registry.size() == 1 && queue.size() == 1 && queue.owners[0].get() == older);
            assert(color.use_count() == 1 && depth.use_count() == 1);
        }
        queue.remaining = -1;
        assert(releaseAfterFence(registry, 7U, pending, collect));
        assert(!releaseAfterFence(registry, 7U, pending, collect));
        assert(queries == 3 && registry.empty() && queue.size() == 3);
        assert(queue.owners[0].get() == older && color.use_count() == 1 && depth.use_count() == 1);
        queue.owners.clear(); // The owner frame's fence completed.
        assert(color.expired() && depth.expired());
    }

    void idleReleaseSkipsCollection() {
        Queue* idle = nullptr;
        Registry registry{{9, {std::make_shared<Object>()}}};
        std::weak_ptr<Object> object = registry.at(9)[0];
        assert(releaseAfterFence(registry, 9U, [&] { return idle; }, [](const auto&, auto) { assert(false); }));
        assert(registry.empty() && object.expired());
    }

    void registerTemporaryBeforeRecording() {
        Queue queue;
        queue.remaining = 0;
        unsigned commands = 0;
        std::weak_ptr<Object> touched;
        const auto record = [&] {
            auto temporary = std::make_shared<Object>();
            touched = temporary;
            retainUntilFence(&queue, [&](auto keep) { keep(temporary.get()); });
            assert(touched.use_count() == 2);
            ++commands;
        };
        try {
            record();
            assert(false);
        } catch (const std::bad_alloc&) { }
        assert(touched.expired() && !commands && !queue.size());
        queue.remaining = -1;
        record();
        assert(commands == 1 && touched.use_count() == 1);
        queue.owners.clear();
        assert(touched.expired());
    }
}

int main() {
    releaseIsAtomic();
    idleReleaseSkipsCollection();
    registerTemporaryBeforeRecording();
}
