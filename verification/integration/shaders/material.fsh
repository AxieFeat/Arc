#version 410
uniform sampler2D diffuse;
uniform sampler2D detail;
#include "palette.glsl"
in vec2 texCoord;
in float light;
out vec4 fragColor;

void main() {
    vec4 color = mix(texture(diffuse, texCoord), texture(detail, texCoord), 0.25);
    fragColor = vec4(color.rgb * palette.tint.rgb * light, 1.0);
}
