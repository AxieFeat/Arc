RaytracingAccelerationStructure scene : register(t0);
RWTexture2D<float4> destination : register(u0);
RWByteAddressBuffer history : register(u1);

cbuffer Parameters : register(b0) {
    float4 pose;
    float4 previous;
    uint frame;
    uint samples;
    uint seed;
};

float2 rotate(float angle, float2 v) {
    float c = cos(angle), s = sin(angle);
    return float2(v.x * c - v.y * s, v.x * s + v.y * c);
}

float random(inout uint state) {
    state = state * 1664525u + 1013904223u;
    uint bits = state ^ (state >> 16);
    return float(bits & 0x00ffffffu) / 16777216.0;
}

uint trace(float3 p, float3 direction, float farT, uint mask, out float distance) {
    RayDesc ray = {p, 0.001, direction, farT};
    RayQuery<RAY_FLAG_FORCE_OPAQUE> q;
    q.TraceRayInline(scene, RAY_FLAG_NONE, mask, ray);
    while (q.Proceed()) {}
    distance = farT;
    if (q.CommittedStatus() == COMMITTED_NOTHING) return 0;
    distance = q.CommittedRayT();
    return q.CommittedInstanceID();
}

[numthreads(8, 8, 1)]
void CSMain(uint2 pixel : SV_DispatchThreadID) {
    uint2 extent;
    destination.GetDimensions(extent.x, extent.y);
    if (any(pixel >= extent)) return;
    uint index = pixel.y * extent.x + pixel.x;
    uint size = extent.x * extent.y;
    float2 uv = (float2(pixel) + 0.5) / float2(extent);
    float2 world = rotate(pose.z, uv * 2.0 - 1.0) + pose.xy;
    float3 p = float3(world, 0);
    float3 n = float3(0, 0, 1);
    float3 mirror = reflect(float3(0, 0, -1), n);
    float distance;
    uint reflected = trace(p, mirror, 4.0, 3, distance);
    float3 color = reflected == 1 ? float3(0.9, 0.28, 0.1) : reflected == 2 ? float3(0.1, 0.72, 0.91) : 0.8;
    float occlusion = 0;
    uint rng = seed ^ (index * 747796405u + frame * 2891336453u);
    for (uint s = 0; s < samples; s++) {
        float a = random(rng) * 6.283185;
        float radius = sqrt(random(rng));
        float3 dir = float3(cos(a) * radius, sin(a) * radius, sqrt(max(0.0, 1.0 - radius * radius)));
        float t;
        if (trace(p, dir, 0.75, 1, t) != 0) occlusion += 1.0 - t / 0.75;
    }
    color *= 1.0 - occlusion / float(samples);

    float2 oldWorld = world;
    if (reflected == 1) oldWorld.x += previous.w - pose.w;
    float2 oldUV = rotate(-previous.z, oldWorld - previous.xy) * 0.5 + 0.5;
    float2 motion = oldUV - uv;
    int2 center = int2(floor((uv + motion) * float2(extent)));
    uint page = (frame & 1) * size;
    float3 sum = 0;
    float weight = 0;
    if (frame > 0) {
        for (int y = -1; y <= 1; ++y) {
            for (int x = -1; x <= 1; ++x) {
                int2 q = center + int2(x, y);
                if (any(q < 0) || any(q >= int2(extent))) continue;
                uint offset = (size - page + q.y * extent.x + q.x) * 32;
                float4 light = asfloat(history.Load4(offset));
                float4 normal = asfloat(history.Load4(offset + 16));
                if (abs(light.a - distance) > 0.01 || dot(normal.xyz, n) < 0.95) continue;
                float w = (x == 0 && y == 0 ? 4.0 : 1.0) * normal.w;
                sum += clamp(light.rgb, color - 0.25, color + 0.25) * w;
                weight += w;
            }
        }
    }
    if (weight > 0) color = lerp(color, sum / weight, min(0.85, weight / (weight + 1.0)));
    history.Store4((page + index) * 32, asuint(float4(color, distance)));
    history.Store4((page + index) * 32 + 16, asuint(float4(n, min(1.0, 0.25 + weight / 12.0))));
    destination[pixel] = float4(color, 1);
}
