#pragma once

// Register every GPU reference before relinquishing its current owner. Vector growth can fail;
// roll back only this group, leaving other in-flight resources and the original owner untouched.
template<class Queue, class Collect>
void retainUntilFence(Queue* queue, Collect collect) {
    if (!queue) return;
    const auto start = queue->size();
    try {
        collect([&](auto* resource) {
            if (resource) queue->emplace_back(resource);
        });
    } catch (...) {
        while (queue->size() > start) queue->pop_back();
        throw;
    }
}

template<class Registry, class Id, class Pending, class Collect>
bool releaseAfterFence(Registry& registry, Id id, Pending pending, Collect collect) {
    auto entry = registry.find(id);
    if (entry == registry.end()) return false;
    retainUntilFence(pending(), [&](auto keep) { collect(entry->second, keep); });
    registry.erase(entry);
    return true;
}
