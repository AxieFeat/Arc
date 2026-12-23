cbuffer Scene : register(b0) {
    float overlay : packoffset(c0);
    float clipY : packoffset(c11.w);
};

Texture2D image : register(t0);
SamplerState filtering : register(s0);

struct Varyings {
    float4 position : SV_Position;
    float2 uv : TEXCOORD0;
};

Varyings VSMain(float3 position : TEXCOORD0) {
    Varyings output;
    output.position = float4(position, 1);
    output.position.y *= clipY;
    output.uv = position.xy * 0.5 + 0.5;
    return output;
}

float4 PSMain(Varyings input) : SV_Target {
    return lerp(image.Sample(filtering, input.uv), 1.0, overlay);
}
