#version 450
layout(location = 0) in vec4 vertex;
layout(push_constant) uniform Frame { vec4 scene; };
layout(location = 0) out vec2 uv;
layout(location = 1) out vec4 color;

void main() {
    uv = vertex.zw;
    vec2 p = vertex.xy;
    color = gl_VertexIndex < 6 ? vec4(0) : vec4(19.0, 32.0, 58.0, 255.0) / 255.0;
    if (scene.w > 0.0) {
        int i = gl_InstanceIndex;
        vec2 center = (vec2(i % 100, i / 100) + 0.5) * 0.02 - 1.0;
        p = center + vertex.xy * vec2(0.019, 0.014);
        float light = 0.55 + 0.45 * max(vertex.y, 0.0);
        color = vec4(vec3(0.18, 0.55 + float(i % 13) / 40.0, 0.26) * light, 1.0);
        if (scene.w > 1.0) {
            p += vec2(0.008, -0.005) * (vertex.y + 0.5);
            color = vec4(0.06, 0.08, 0.1, 1.0);
        }
    }
    float c = cos(scene.z), s = sin(scene.z);
    gl_Position = vec4(mat2(c, -s, s, c) * (p - scene.xy), 0.0, 1.0);
    gl_Position.y *= -1.0;
}
