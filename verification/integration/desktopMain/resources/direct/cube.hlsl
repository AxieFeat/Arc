cbuffer Scene : register(b0) {
    float angle : packoffset(c0);
    float aspect : packoffset(c0.y);
    float clipY : packoffset(c11.w);
};

Texture2D image : register(t0);
SamplerState filtering : register(s0);

struct Varyings {
    float4 position : SV_Position;
    float2 uv : TEXCOORD0;
    float light : TEXCOORD1;
};

float3 rotate(float3 v) {
    float s, c;
    sincos(angle, s, c);
    float z = c * v.z - s * v.x;
    return float3(c * v.x + s * v.z, 0.8 * v.y - 0.6 * z, 0.6 * v.y + 0.8 * z);
}

Varyings VSMain(float3 position : TEXCOORD0, float2 uv : TEXCOORD1, float3 normal : TEXCOORD2) {
    float3 p = rotate(position);
    Varyings output;
    output.position = float4(p.x / aspect, p.y * clipY, 0.5 - p.z * 0.5, 1);
    output.uv = uv;
    output.light = 0.45 + 0.55 * abs(rotate(normal).z);
    return output;
}

float4 PSMain(Varyings input) : SV_Target {
    return float4(image.Sample(filtering, input.uv).rgb * input.light, 1);
}
