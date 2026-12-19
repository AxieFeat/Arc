#include <metal_stdlib>
using namespace metal;

struct Output {
    float4 position [[position]];
    float2 uv;
    float4 color;
};

vertex Output arcVertex(
    const device float4* vertices [[buffer(0)]],
    constant float4& scene [[buffer(1)]],
    uint index [[vertex_id]],
    uint i [[instance_id]]
) {
    float4 point = vertices[index];
    float2 p = point.xy;
    float4 color = index < 6 ? float4(0) : float4(19, 32, 58, 255) / 255.0f;

    if (scene.w > 0) {
        float2 center = (float2(i % 100, i / 100) + 0.5f) * 0.02f - 1.0f;
        p = center + point.xy * float2(0.019f, 0.014f);
        float light = 0.55f + 0.45f * max(point.y, 0.0f);
        color = float4(float3(0.18f, 0.55f + float(i % 13) / 40.0f, 0.26f) * light, 1);
        if (scene.w > 1) {
            p += float2(0.008f, -0.005f) * (point.y + 0.5f);
            color = float4(0.06f, 0.08f, 0.1f, 1);
        }
    }

    float c = cos(scene.z), s = sin(scene.z);
    float2 rotated = float2x2(float2(c, -s), float2(s, c)) * (p - scene.xy);
    return { float4(rotated, 0, 1), point.zw, color };
}

fragment float4 arcFragment(Output in [[stage_in]], texture2d<float> image [[texture(0)]], sampler nearestSample [[sampler(0)]]) {
    return in.color.a > 0.5f ? in.color : image.sample(nearestSample, in.uv);
}
