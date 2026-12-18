struct Palette {
    vec4 tint;
};
layout(std140) uniform MaterialData {
    Palette palette;
};
