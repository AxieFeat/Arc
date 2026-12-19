package arc.samples

import arc.Application
import arc.d3d.Direct3DContext
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.IndexedCommands
import arc.graphics.MemoryUsage
import arc.graphics.PixelRect
import arc.graphics.PngSink
import arc.graphics.RenderTarget
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.TextureSampling
import arc.graphics.vertex.IndexType
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.InstanceWriter
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.shader.ShaderInstance
import korlibs.math.geom.Vector2F
import kotlinx.io.files.Path
import java.io.File
import java.util.Properties
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

private const val TREES = 10_000
private const val STRIDE = 68
private const val OVERLAY = "overlay"
private const val LIMIT = 1.03f

@Suppress("MagicNumber")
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

@Suppress("MagicNumber")
internal fun GeometrySample.measureForest() {
    val camera = Vector2F(0.25f, 0f)
    for (count in intArrayOf(1, TREES, 100_000)) {
        scoped {
            val forest = DirectForest(this, count)
            forest.verify("forest-$count", camera)
            forest.profile(camera)
        }
    }
}

@Suppress("MagicNumber")
private class DirectForest(private val scene: GeometrySample, private val count: Int = TREES) {

    private val side = ceil(sqrt(count.toDouble())).toInt()
    private val transforms = Array(count) { transform(it, side) }
    private val colors = Array(count) { tint(it, false) }

    private val context = scene.context
    private val mesh = Mesh(scene.treeVertices(IntArray(7) { it }), scene.indices(TREE_INDICES, IndexType.UINT16, first = 2))
    private val direct = scene.own(InstanceBuffer.create(InstanceFormat.TRANSFORM_COLOR, count, device = scene.device))
    private val target = scene.own(scene.device.createRenderTarget(scene.width, scene.height))
    private val sampler = scene.own(scene.device.createSampler(TextureSampling.NEAREST))
    private val screen = scene.screenTriangle()
    private val trees = scene.graphicsProgram("trees", mapOf("camera" to 0, "shadow" to 2), TREES_VERTEX, TREE_FRAGMENT)
    private val overlay = scene.graphicsProgram(OVERLAY, mapOf(OVERLAY to 0), SCREEN_VERTEX, SCREEN_FRAGMENT)
    private val gpu = if (scene.device.capabilities.compute && scene.device.capabilities.geometry.maxIndirectDraws > 0 &&
        !java.lang.Boolean.getBoolean("arc.sample.compatible")
    ) ForestCulling(scene, count) {
        for (i in transforms.indices) add(transforms[i], colors[i])
    } else null

    private fun compact(camera: Vector2F) {
        direct.update {
            for (i in transforms.indices) {
                val matrix = transforms[i]
                if (abs(matrix.v03 + camera.x) <= LIMIT && abs(matrix.v13 + camera.y) <= LIMIT) {
                    add(matrix, colors[i])
                }
            }
        }
    }

    fun profile(camera: Vector2F) {
        fun measure(path: String, culling: ForestCulling?) {
            val key = "forest-$count-$path"
            scene.stats.reset()
            val frames = scene.profileFrames(key) {
                if (culling == null) compact(camera) else culling.compact(camera)
                draw(camera, culling)
            }
            check(scene.stats.draws == frames * 5L)
            scene.report["$key.draws"] = scene.stats.draws.toString()
            scene.report["$key.uploadBytesPerFrame"] = (scene.stats.uploadBytes / frames).toString()
            scene.report["$key.geometryCacheMisses"] = scene.stats.geometryCacheMisses.toString()
        }

        measure("cpu", null)
        if (gpu != null) measure("gpu", gpu)
    }

    fun verify(name: String, camera: Vector2F) {
        if (target.width != scene.width || target.height != scene.height) check(target.resize(scene.width, scene.height))
        compact(camera)
        scene.report["$name-visible"] = direct.count.toString()
        scene.report["culling"] = if (gpu == null) "cpu" else "compute + indexed indirect"
        val cpu = scene.render("$name-cpu") { draw(camera, null) }
        check(cpu.argb(cpu.width / 2, cpu.height / 2) == -1)
        if (gpu == null) return

        scene.stats.reset()
        val actual = scene.render("$name-gpu") {
            gpu.compact(camera)
            draw(camera, gpu)
            gpu.copyCount()
        }
        check(actual.pixels.contentEquals(cpu.pixels)) { "Indirect draw changed $name" }
        check(gpu.count() == direct.count)
        check(scene.stats.draws == 5L)
    }

    private fun draw(camera: Vector2F, culling: ForestCulling?) {
        context.beginScopedPass().use {
            context.bindTarget(target)
            context.resetViewport()
            context.clearTarget(0.23f, 0.32f, 0.24f, 1f)
            trees.bind()
            trees.setUniform("camera", camera)
            for (pass in 1 downTo 0) {
                trees.setUniform("shadow", pass.toFloat())
                if (culling == null) context.drawer.draw(mesh, instances = direct)
                else culling.draw(mesh)
            }
        }
        resolve(target)
    }

    private fun resolve(image: RenderTarget) {
        overlay.bind()
        overlay.setUniform("image", 0)
        overlay.setUniform(OVERLAY, 0f)
        context.bindSampler(sampler)
        context.bindTexture(image.colorTexture)
        context.drawer.draw(screen)
        val x = image.width / 2
        val y = image.height / 2
        context.beginScopedPass().use {
            overlay.setUniform(OVERLAY, 1f)
            context.setScissor(PixelRect(x - 8, y - 1, 17, 3))
            context.drawer.draw(screen)
            context.setScissor(PixelRect(x - 1, y - 8, 3, 17))
            context.drawer.draw(screen)
        }
    }
}

@Suppress("MagicNumber")
private class ForestCulling(private val scene: GeometrySample, private val total: Int, fill: InstanceWriter.() -> Unit) {

    private val input = stream()
    private val visible = stream()
    private val arguments = scene.buffer(
        IndexedCommands.BYTES, MemoryUsage.DYNAMIC, BufferUsage.INDIRECT, BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE
    )
    private val commands = IndexedCommands(BufferRange(arguments), 1)
    private val audit = scene.buffer(4, MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
    private val slots = listOf(StorageBuffer(input.range), StorageBuffer(visible.range), StorageBuffer(commands.arguments))
    private val pipeline = scene.own(scene.device.createComputePipeline(
        if (scene.context is Direct3DContext) "/direct/cull.cs" else CULL,
        listOf(ComputeBinding(StorageAccess.READ), ComputeBinding(StorageAccess.READ_WRITE), ComputeBinding(StorageAccess.READ_WRITE)), 3
    ))

    init {
        input.update(fill)
        // The atomic append only overwrites a prefix. Keep the entire published range initialized.
        visible.update(fill)
    }

    private fun stream(): InstanceBuffer {
        val storage = scene.buffer(total * STRIDE, MemoryUsage.STATIC, BufferUsage.STORAGE, BufferUsage.VERTEX)
        return scene.own(InstanceBuffer.view(BufferRange(storage), InstanceFormat.TRANSFORM_COLOR, total))
    }

    fun compact(camera: Vector2F) {
        packed(IndexedCommands.BYTES) { data ->
            data[0] = TREE_INDICES.size
            data[4] = 0
            data[8] = 2
            data[12] = 0
            data[16] = 0
            arguments.write(data)
        }
        pipeline.dispatch(slots, (total + 63) / 64, constants = intArrayOf(camera.x.toBits(), camera.y.toBits(), total))
    }

    fun draw(mesh: Mesh) = scene.context.drawer.drawIndexedIndirect(mesh, commands, visible)

    fun copyCount() = arguments.copyTo(audit, 4, sourceOffset = 4)

    fun count() = audit.read().intAt(0)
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

@Suppress("MagicNumber")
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

private const val TREES_VERTEX = """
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

private const val SCREEN_VERTEX = """
    #version 410
    layout(location = 0) in vec3 position;
    out vec2 uv;

    void main() {
        gl_Position = vec4(position, 1.0);
        uv = position.xy * 0.5 + 0.5;
    }
"""

private const val SCREEN_FRAGMENT = """
    #version 410
    in vec2 uv;
    uniform sampler2D image;
    uniform float overlay;
    out vec4 result;

    void main() {
        result = mix(texture(image, uv), vec4(1), overlay);
    }
"""

private const val CULL = """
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
