cbuffer Scene : register(b0) {
    float2 camera : packoffset(c0);
    float shadow : packoffset(c0.z);
    float clipY : packoffset(c11.w);
};

struct Varyings {
    float4 position : SV_Position;
    float4 tint : TEXCOORD0;
};

Varyings VSMain(float3 position : TEXCOORD0, float4 x : TEXCOORD1, float4 y : TEXCOORD2,
                float4 z : TEXCOORD3, float4 w : TEXCOORD4, float4 tint : TEXCOORD5) {
    float4 p = position.x * x + position.y * y + position.z * z + w;
    p.xy += camera + shadow * float2(0.008, -0.005) * (position.y + 1);
    Varyings output;
    p.y *= clipY;
    output.position = p;
    output.tint = lerp(tint, float4(0.06, 0.08, 0.1, 1), shadow);
    return output;
}

float4 PSMain(Varyings input) : SV_Target {
    return input.tint;
}
