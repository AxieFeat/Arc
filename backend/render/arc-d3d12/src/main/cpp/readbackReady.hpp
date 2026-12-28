#pragma once

#include <cstdint>
#include <stdexcept>

// GetCompletedValue reserves UINT64_MAX for removal. Never report a completed copy on that path.
template<class CheckRemoval>
bool readbackReady(std::uint64_t completed, std::uint64_t lastWrite, CheckRemoval checkRemoval) {
    if (completed != UINT64_MAX) return completed >= lastWrite;
    checkRemoval();
    throw std::runtime_error("D3D12 fence reported device removal");
}
