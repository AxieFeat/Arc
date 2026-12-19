package arc.samples

import arc.input.CameraActions
import kotlin.math.cos
import kotlin.math.sin

/**
 * Shared vertex data and camera for the embedded samples.
 */
@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class PortableScene(val forest: Boolean) {

    private val control = ControlFrame(0)
    val pixels = control.texture()
    val vertices = FloatArray(36)
    val parameters = FloatArray(4)
    val instances = if (forest) 10_000 else 1

    init {
        val points = control.background + control.triangle
        points.forEachIndexed { index, point ->
            val start = index * 4
            vertices[start] = point.x
            vertices[start + 1] = point.y
            vertices[start + 2] = point.u
            vertices[start + 3] = point.v
        }
        parameters[3] = if (forest) 1f else 0f
    }

    inline fun draw(triangles: (Int, Int, Int, FloatArray) -> Unit) {
        if (forest) {
            parameters[3] = 2f
            triangles(6, 3, instances, parameters)
            parameters[3] = 1f
            triangles(6, 3, instances, parameters)
        } else {
            triangles(0, 9, 1, parameters)
        }
    }

    fun step(actions: CameraActions, elapsed: Double) {
        val delta = elapsed.coerceIn(0.0, 0.1).toFloat()
        if (actions.captured) {
            parameters[2] += actions.look.x * 0.004f
            parameters[1] += actions.look.y * 0.002f
        }
        val angle = parameters[2]
        val x = actions.move.x * delta
        val y = actions.move.y * delta
        parameters[0] += x * cos(angle) - y * sin(angle)
        parameters[1] += x * sin(angle) + y * cos(angle)
    }
}

internal const val PORTABLE_VERTEX = """#version 300 es
precision highp float;
layout(location = 0) in vec4 vertex;
uniform vec4 scene;
out vec2 uv;
out vec4 color;

void main() {
    uv = vertex.zw;
    vec2 p = vertex.xy;
    color = gl_VertexID < 6 ? vec4(0) : vec4(19.0, 32.0, 58.0, 255.0) / 255.0;
    if (scene.w > 0.0) {
        int i = gl_InstanceID;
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
}
"""

internal const val PORTABLE_FRAGMENT = """#version 300 es
precision highp float;
uniform sampler2D image;
in vec2 uv;
in vec4 color;
out vec4 result;

void main() {
    result = color.a > 0.5 ? color : texture(image, uv);
}
"""
