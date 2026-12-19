RaytracingAccelerationStructure scene : register(t0);
RWTexture2D<float4> destination : register(u0);
RWByteAddressBuffer hits : register(u1);

cbuffer Parameters : register(b0) {
    uint mask;
    uint alpha;
};

[numthreads(8, 8, 1)]
void CSMain(uint2 pixel : SV_DispatchThreadID) {
    uint2 extent;
    destination.GetDimensions(extent.x, extent.y);
    if (any(pixel >= extent)) return;

    float2 p = (float2(pixel) + 0.5) * 2.0 / float2(extent) - 1.0;
    RayDesc ray = {float3(p, 0), 0.001, float3(0, 0, 1), 1.0};
    RayQuery<RAY_FLAG_NONE> q;
    q.TraceRayInline(scene, RAY_FLAG_NONE, mask, ray);
    while (q.Proceed()) {
        if (q.CandidateType() != CANDIDATE_NON_OPAQUE_TRIANGLE) continue;
        if (q.CandidateInstanceID() == 4 || alpha == 0 || abs(q.CandidateTriangleBarycentrics().y - 0.5) > 0.08) {
            q.CommitNonOpaqueTriangleHit();
        }
    }

    uint id = q.CommittedStatus() == COMMITTED_NOTHING ? 0 : q.CommittedInstanceID();
    hits.Store((pixel.y * extent.x + pixel.x) * 4, id);
    destination[pixel] = float4(id == 0 ? float3(0.92, 0.82, 0.63) : float3(0.08, 0.15, 0.18), 1);
}
