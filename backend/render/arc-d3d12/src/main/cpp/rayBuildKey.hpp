#pragma once

#include <cstdint>
#include <limits>
#include <optional>

// DXR allows the vertex address/positions and TLAS instance descriptions to change in an update,
// not the number/formats of inputs or the index contents. The caller must still request a rebuild
// for topology changes not observable from descriptors (e.g. active triangles becoming inactive).
struct RayBuildKey {
    bool topLevel = false, transformed = false;
    std::uint32_t descriptions = 0, buildFlags = 0;
    std::uint32_t geometryFlags = 0, vertexCount = 0, vertexFormat = 0;
    std::uint64_t vertexStride = 0;
    std::uint32_t indexCount = 0, indexFormat = 0, indexBuffer = 0, indexOffset = 0;
    std::uint64_t indexRevision = 0;

    static RayBuildKey instances(std::uint32_t count, std::uint32_t flags) {
        return {.topLevel = true, .descriptions = count, .buildFlags = flags};
    }

    template<class Geometry>
    static RayBuildKey triangles(std::uint32_t count, std::uint32_t flags, const Geometry& geometry,
            std::uint32_t index, std::uint32_t offset, std::uint64_t revision) {
        const auto& input = geometry.Triangles;
        return {
            .transformed = input.Transform3x4 != 0, .descriptions = count, .buildFlags = flags,
            .geometryFlags = std::uint32_t(geometry.Flags), .vertexCount = input.VertexCount,
            .vertexFormat = std::uint32_t(input.VertexFormat), .vertexStride = input.VertexBuffer.StrideInBytes,
            .indexCount = input.IndexCount, .indexFormat = std::uint32_t(input.IndexFormat),
            .indexBuffer = index, .indexOffset = index ? offset : 0, .indexRevision = index ? revision : 0
        };
    }

    bool operator==(const RayBuildKey&) const = default;

    bool canRefit(const std::optional<RayBuildKey>& previous, bool requested, bool dynamic,
            std::uint64_t capacity, std::uint64_t required) const {
        return requested && dynamic && previous && *previous == *this && required && capacity >= required &&
            indexRevision != std::numeric_limits<std::uint64_t>::max();
    }
};
