@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgpu

import arc.graphics.CanvasProgram
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

private const val INSTANCES = 130
private const val VERTEX_STAGE = """
struct Vertex { @builtin(position) position: vec4f, @location(0) tint: vec4f }
@group(0) @binding(0) var<uniform> scene: vec4f;
@vertex fn main(@location(0) point: vec4f, @location(1) tint: vec4f, @builtin(instance_index) index: u32) -> Vertex {
    let x = 2.0 * (f32(index) + point.x) / $INSTANCES.0 - 1.0;
    return Vertex(vec4f(x,point.y,0,1), tint*scene);
}
"""
private const val FRAGMENT_STAGE = """
@fragment fn main(@location(0) tint: vec4f) -> @location(0) vec4f { return tint; }
"""
private const val COMPUTE_STAGE = """
@group(0) @binding(0) var<storage, read_write> colors: array<u32>;
@compute @workgroup_size(64) fn main(@builtin(global_invocation_id) id: vec3u) {
    if (id.x < arrayLength(&colors)) { colors[id.x] = select(0xff00ff00u, 0xff0000ffu, (id.x & 1u) == 0u); }
}
"""

/** A non-multiple of the 64-wide workgroup must draw the same RGBA pixels on all three input paths. */
internal class CanvasComputeTest {

    @Test
    fun matchesCpuInstancePixels() = runTest {
        val host = colorReadback(INSTANCES)
        val vertices = floatArrayOf(
            0f, -1f, 0f, 0f, 1f, -1f, 0f, 0f, 0f, 1f, 0f, 0f,
            0f, 1f, 0f, 0f, 1f, -1f, 0f, 0f, 1f, 1f, 0f, 0f,
        )
        val colors = IntArray(INSTANCES) { if (it % 2 == 0) 0xff0000ff.toInt() else 0xff00ff00.toInt() }
        val programs = listOf(
            CanvasProgram(vertices, colors, host.image, VERTEX_STAGE, FRAGMENT_STAGE),
            CanvasProgram(vertices, IntArray(INSTANCES), host.image, VERTEX_STAGE, FRAGMENT_STAGE, COMPUTE_STAGE),
            CanvasProgram.computedColors(vertices, INSTANCES, host.image, VERTEX_STAGE, FRAGMENT_STAGE, COMPUTE_STAGE),
        )
        val white = floatArrayOf(1f, 1f, 1f, 1f)
        for (program in programs) {
            val staging = colorStaging(INSTANCES)
            try {
                webGPU(host.canvas, program, ::error).use { renderer ->
                    renderer.begin()
                    val count = vertices.size / 4
                    assertFails { renderer.triangles(0, count, INSTANCES + 1, white) }
                    renderer.triangles(0, count, INSTANCES, white)
                    renderer.end()
                    host.checkColors().await()
                }
                assertEquals(if (program.compute == null) 1 else 0, staging.arrays)
            } finally {
                staging.close()
            }
        }
    }
}
