package arc.samples

import arc.Application
import arc.d3d.Direct3DContext
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.graphics.PngSink
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import korlibs.math.geom.Vector2F
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties

internal const val FOREST_SIZE = 10_000

internal const val FOREST_INSTANCE_BYTES = 68

internal const val OVERLAY = "overlay"

internal const val LIMIT = 1.03f

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun Application.runDirectForest(directory: File, report: Properties) {
    val output = Path(directory.absolutePath)
    GeometrySample(this, false) { name, image -> PngSink.write(image, output, "$name.png") }.use { scene ->
        val forest = DirectForest(scene)
        val camera = CameraScene(window.width, window.height)
        val inputs = CameraScenario.record(camera)
        camera.replay(inputs)
        val position = camera.camera.position
        val shift = Vector2F(position.x, position.z - 3f)
        check(shift.x != 0f || shift.y != 0f)
        forest.verify("initial", Vector2F(0f, 0f))
        forest.verify("moved", shift)
        val original = window.metrics
        window.resize(original.logicalWidth * 3 / 4, original.logicalHeight * 3 / 4)
        window.pollEvents()
        check(window.width != original.framebufferWidth)
        forest.verify("resized", shift)
        val caps = scene.device.capabilities
        report["compute"] = caps.compute.toString()
        report["maxStorageBuffers"] = caps.maxStorageBuffers.toString()
        report["maxIndirectDraws"] = caps.geometry.maxIndirectDraws.toString()
        report["instancing"] = caps.geometry.instancing.toString()
        report["maxTextureDimension"] = caps.maxTextureDimension.toString()
        report["inputFrames"] = inputs.size.toString()
        report.putAll(scene.report)
    }
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.measureForest() {
    val camera = Vector2F(0.25f, 0f)
    for (count in intArrayOf(1, FOREST_SIZE, 100_000)) {
        scoped {
            val forest = DirectForest(this, count)
            forest.verify("forest-$count", camera)
            forest.profile(camera)
        }
    }
}

internal fun GeometrySample.graphicsProgram(
    name: String,
    offsets: Map<String, Int>,
    vertex: String,
    fragment: String
): ShaderInstance {
    val driver = context
    if (driver !is Direct3DContext) return shader(vertex, fragment)
    val shader = own(driver.program(GeometrySample::class.java, "/direct/$name", offsets))
    shader.compileShaders()
    return shader
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal fun GeometrySample.screenTriangle(): VertexBufferView {
    val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    val buffer = buffer(36, MemoryUsage.STATIC, BufferUsage.VERTEX)
    packed(36) { data ->
        val vertices = floatArrayOf(-1f, -1f, 0f, 3f, -1f, 0f, -1f, 3f, 0f)
        vertices.forEachIndexed { index, value -> data[index * 4] = value }
        buffer.write(data)
    }
    return own(VertexBufferView(BufferRange(buffer), format, vertices = 3))
}

internal const val TREES_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    layout(location = 1) in mat4 model;
    layout(location = 5) in vec4 color;
    uniform vec2 camera;
    uniform float shadow;
    out vec4 tint;

    void main() {
        vec4 p = model * vec4(position, 1.0);
        p.xy += camera + shadow * vec2(0.008, -0.005) * (position.y + 1.0);
        gl_Position = p;
        tint = mix(color, vec4(0.06, 0.08, 0.1, 1.0), shadow);
    }
"""

internal const val SCREEN_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    out vec2 uv;

    void main() {
        gl_Position = vec4(position, 1.0);
        uv = position.xy * 0.5 + 0.5;
    }
"""

internal const val SCREEN_FRAGMENT = """
    #version 410
    in vec2 uv;
    uniform sampler2D image;
    uniform float overlay;
    out vec4 result;

    void main() {
        result = mix(texture(image, uv), vec4(1), overlay);
    }
"""

internal const val CULL = """
    #version 450
    layout(local_size_x = 64) in;
    layout(std430, binding = 0) readonly buffer InputTrees { uint trees[]; };
    layout(std430, binding = 1) buffer OutputTrees { uint visible[]; };
    layout(std430, binding = 2) buffer Arguments { uint arguments[]; };
    layout(push_constant) uniform Parameters { vec2 camera; uint count; };

    void main() {
        uint index = gl_GlobalInvocationID.x;
        if (index >= count) return;
        uint source = index * 17;
        vec2 center = uintBitsToFloat(uvec2(trees[source + 12], trees[source + 13])) + camera;
        if (any(greaterThan(abs(center), vec2(1.03)))) return;
        uint target = atomicAdd(arguments[1], 1) * 17;
        for (uint i = 0; i < 17; i++) visible[target + i] = trees[source + i];
    }
"""
