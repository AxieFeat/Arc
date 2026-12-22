cbuffer Scene : register(b0) {
    float2 camera;
    uint count;
};

RWByteAddressBuffer trees : register(u0);
RWByteAddressBuffer visible : register(u1);
RWByteAddressBuffer arguments : register(u2);

[numthreads(64, 1, 1)]
void CSMain(uint index : SV_DispatchThreadID) {
    if (index >= count) return;
    uint source = index * 68;
    float2 center = asfloat(trees.Load2(source + 48)) + camera;
    if (any(abs(center) > 1.03)) return;

    uint slot;
    arguments.InterlockedAdd(4, 1, slot);
    uint target = slot * 68;
    [unroll] for (uint offset = 0; offset < 64; offset += 16) {
        visible.Store4(target + offset, trees.Load4(source + offset));
    }
    visible.Store(target + 64, trees.Load(source + 64));
}
