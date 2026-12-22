RaytracingAccelerationStructure scene : register(t0);
RWTexture2D<float4> destination : register(u0);
RWByteAddressBuffer accumulation : register(u1);

cbuffer Parameters : register(b0) {
    uint seed;
    uint previous;
    uint samples;
    uint bounces;
    float lightX;
    uint indirectOnly;
};

struct Payload {
    uint id;
    float distance;
};

[shader("miss")]
void miss(inout Payload hit) {
    hit.id = 0;
    hit.distance = 0;
}

[shader("closesthit")]
void closest(inout Payload hit, in BuiltInTriangleIntersectionAttributes attributes) {
    hit.id = InstanceID();
    hit.distance = RayTCurrent();
}

[shader("anyhit")]
void cutout(inout Payload hit, in BuiltInTriangleIntersectionAttributes attributes) {
    if (InstanceID() == 7 && abs(attributes.barycentrics.y - 0.5) <= 0.08) IgnoreHit();
}

Payload castRay(float3 origin, float3 direction, float farT, uint flags) {
    RayDesc ray = {origin, 0.0001, direction, farT};
    Payload hit = (Payload)0;
    TraceRay(scene, flags, 255, 0, 0, 0, ray, hit);
    return hit;
}

float random(inout uint state) {
    state = state * 747796405u + 2891336453u;
    uint word = ((state >> ((state >> 28u) + 4u)) ^ state) * 277803737u;
    return float(((word >> 22u) ^ word) & 0x00ffffff) / 16777216.0;
}

float3 surface(uint id) {
    if (id == 1) return float3(0,0,1);
    if (id == 2) return float3(0,0,-1);
    if (id == 3) return float3(1,0,0);
    if (id == 4) return float3(-1,0,0);
    return id == 5 ? float3(0,1,0) : float3(0,-1,0);
}

float3 path(float3 direction, inout uint state) {
    float3 origin = float3(0,0,0.94);
    float3 radiance = 0;
    float3 throughput = 1;
    for (uint bounce = 0; bounce < min(bounces, 8u); ++bounce) {
        Payload hit = castRay(origin, direction, 10.0, RAY_FLAG_NONE);
        uint id = hit.id;
        if (id == 0) break;
        float3 normal = surface(id);
        origin += direction * hit.distance + normal * 0.001;
        float3 base = id == 3 ? float3(0.85,0.12,0.06) : id == 4 ? float3(0.06,0.65,0.1) : 0.73;
        throughput *= base;
        if (indirectOnly == 0 || bounce > 0) {
            float offsetX = random(state) - 0.5;
            float3 light = float3(lightX,0.75,-0.25) + float3(offsetX, 0, random(state) - 0.5) * 0.4;
            float3 delta = light - origin;
            float distance = length(delta);
            float3 L = delta / distance;
            hit = castRay(origin, L, distance - 0.0001, RAY_FLAG_ACCEPT_FIRST_HIT_AND_END_SEARCH);
            if (hit.id == 0) radiance += throughput * max(dot(L,normal), 0.0) / max(distance * distance, 0.02);
        }
        float3 x = normalize(cross(normal, abs(normal.y) > 0.5 ? float3(1,0,0) : float3(0,1,0)));
        float3 y = cross(normal,x);
        float a = random(state) * 6.283185;
        float r = sqrt(random(state));
        direction = (x * cos(a) + y * sin(a)) * r + normal * sqrt(max(0.0, 1.0 - r*r));
    }
    return radiance;
}

[shader("raygeneration")]
void generate() {
    uint2 pixel = uint2(DispatchRaysIndex().xy);
    uint index = DispatchRaysIndex().y * DispatchRaysDimensions().x + DispatchRaysIndex().x;
    float3 sum = previous == 0 ? 0 : asfloat(accumulation.Load3(index * 16));
    for (uint i = 0; i < samples; i++) {
        uint state = seed ^ (index * 1664525u + (previous + i) * 1013904223u);
        float jitterX = random(state);
        float2 uv = (float2(pixel) + float2(jitterX, random(state))) / float2(DispatchRaysDimensions().xy);
        sum += path(normalize(float3(uv * 2.0 - 1.0, -0.85)), state);
    }
    float weight = float(previous + samples);
    accumulation.Store4(index * 16, asuint(float4(sum, weight)));
    float3 color = sum / weight;
    destination[pixel] = float4(sqrt(color / (1.0 + color)), 1.0);
}
