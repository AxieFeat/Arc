#version 410
layout(location = 0) in vec3 position;
layout(location = 1) in vec2 uv;
layout(location = 2) in vec3 normal;

uniform mat3 orientation;

out vec2 texCoord;
out float light;

void main() {
    vec3 p = orientation * position;
    gl_Position = vec4(p.x * 0.6, p.y, -p.z, 1.0);
    texCoord = uv;
    light = 0.5 + 0.5 * abs((orientation * normal).z);
}
