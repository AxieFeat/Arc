package arc.samples

internal val webVertex = PORTABLE_VERTEX
    .replace("uniform vec4 scene;", "layout(location = 1) in vec4 tint;\nuniform vec4 scene;")
    .replace("vec3(0.18, 0.55 + float(i % 13) / 40.0, 0.26)", "tint.rgb")

internal const val TREE_COLORS = """
@group(0) @binding(0) var<storage, read_write> colors: array<u32>;

@compute @workgroup_size(64)
fn main(@builtin(global_invocation_id) id: vec3u) {
    if (id.x < arrayLength(&colors)) {
        colors[id.x] = 0xff50c800u | (id.x & 255u);
    }
}
"""

internal const val WEB_VERTEX = """
struct Output {
    @builtin(position) position: vec4f,
    @location(0) uv: vec2f,
    @location(1) color: vec4f,
}

@group(0) @binding(0) var<uniform> scene: vec4f;

@vertex
fn main(@location(0) point: vec4f, @location(1) tint: vec4f,
        @builtin(vertex_index) index: u32, @builtin(instance_index) i: u32) -> Output {
    var p = point.xy;
    var color = select(vec4f(0), vec4f(19,32,58,255) / 255.0, index >= 6u);
    if (scene.w > 0) {
        let center = (vec2f(f32(i % 100u), f32(i / 100u)) + 0.5) * 0.02 - 1.0;
        p = center + point.xy * vec2f(0.019, 0.014);
        color = vec4f(tint.rgb * (0.55 + 0.45 * max(point.y, 0.0)), 1.0);
        if (scene.w > 1) {
            p += vec2f(0.008, -0.005) * (point.y + 0.5);
            color = vec4f(0.06, 0.08, 0.1, 1);
        }
    }
    let c = cos(scene.z);
    let s = sin(scene.z);
    let rotated = mat2x2f(c, -s, s, c) * (p - scene.xy);
    return Output(vec4f(rotated, 0, 1), point.zw, color);
}
"""

internal const val WEB_FRAGMENT = """
@group(0) @binding(1) var image: texture_2d<f32>;
@group(0) @binding(2) var pointSampler: sampler;

@fragment
fn main(@location(0) uv: vec2f, @location(1) color: vec4f) -> @location(0) vec4f {
    return select(textureSample(image, pointSampler, uv), color, color.a > 0.5);
}
"""
