#include "../../main/cpp/rayBuildKey.hpp"
#include <cassert>

// Mirrors the geometry members consumed by the production factory, without requiring the Windows SDK.
struct Geometry {
    unsigned Flags = 0;
    struct {
        unsigned Transform3x4 = 0;
        unsigned VertexCount = 12, VertexFormat = 6;
        struct { unsigned StartAddress = 1024, StrideInBytes = 16; } VertexBuffer;
        unsigned IndexCount = 6, IndexFormat = 57;
    } Triangles;
};

int main() {
    Geometry geometry;
    const auto key = [&](unsigned index = 7, unsigned offset = 0, std::uint64_t revision = 1) {
        return RayBuildKey::triangles(1, 5, geometry, index, offset, revision);
    };
    const auto previous = key();
    const auto refit = [&](const RayBuildKey& next) { return next.canRefit(previous, true, true, 512, 512); };
    assert(!previous.canRefit({}, true, true, 512, 512));
    assert(!previous.canRefit(previous, false, true, 512, 512));
    assert(!previous.canRefit(previous, true, false, 512, 512));
    assert(!previous.canRefit(previous, true, true, 511, 512));
    assert(refit(key()));

    geometry.Triangles.VertexBuffer.StartAddress += 256; // a deformed/relocated vertex buffer is legal
    assert(refit(key()));
    geometry.Triangles.VertexCount = 18;                // index count alone is not the primitive build layout
    assert(!refit(key()));
    geometry.Triangles.VertexCount = 12;
    geometry.Triangles.VertexBuffer.StrideInBytes = 20;
    assert(!refit(key()));
    geometry.Triangles.VertexBuffer.StrideInBytes = 16;
    ++geometry.Triangles.VertexFormat; assert(!refit(key())); --geometry.Triangles.VertexFormat;
    ++geometry.Triangles.IndexCount; assert(!refit(key())); --geometry.Triangles.IndexCount;
    ++geometry.Triangles.IndexFormat; assert(!refit(key())); --geometry.Triangles.IndexFormat;
    ++geometry.Flags; assert(!refit(key())); --geometry.Flags;
    ++geometry.Triangles.Transform3x4; assert(!refit(key())); --geometry.Triangles.Transform3x4;
    assert(!refit(key(8)) && !refit(key(7, 4)) && !refit(key(7, 0, 2)));
    assert(!refit(RayBuildKey::triangles(2, 5, geometry, 7, 0, 1)));
    assert(!refit(RayBuildKey::triangles(1, 1, geometry, 7, 0, 1)));
    assert(!refit(RayBuildKey::instances(1, 5)));

    const auto saturated = key(7, 0, UINT64_MAX);
    assert(!saturated.canRefit(saturated, true, true, 512, 512));
    geometry.Triangles.IndexCount = geometry.Triangles.IndexFormat = 0;
    const auto noIndex = key(0);
    assert(noIndex.canRefit(key(0, 8, 2), true, true, 512, 512));

    const auto top = RayBuildKey::instances(37, 5);
    // Instance transforms, masks and referenced BLAS may change; only the instance count/flags are fixed.
    assert(top.canRefit(RayBuildKey::instances(37, 5), true, true, 512, 512));
    assert(!top.canRefit(RayBuildKey::instances(38, 5), true, true, 512, 512));
    assert(!top.canRefit(RayBuildKey::instances(37, 1), true, true, 512, 512));
}
