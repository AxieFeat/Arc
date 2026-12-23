package arc.renderer

import arc.graphics.BlendState
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.shader.ShaderInstance
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector4F

private const val CHANNEL_MAX = 255f

/**
 * Groups opaque draws by material and geometry, then blends transparent draws back to front using standard increasing window depth.
 * A transparent mesh with local bounds sorts by their center projected through its model and view-projection transforms.
 * Without bounds, its model origin remains the sort point. Equal depths keep submission order. A bounded center at or behind the
 * eye, or a nonfinite projected depth, sorts last. This is a per-mesh approximation: split intersecting or interleaved surfaces
 * when they cannot be composited correctly in one order.
 *
 * @param context Borrowed render context.
 * @param embedded Whether to generate OpenGL ES shader sources.
 * @param instancing Whether to combine adjacent compatible draws when the device supports it.
 */
class ForwardRenderer(
    private val context: RenderContext,
    private val embedded: Boolean = false,
    var instancing: Boolean = true
) : Renderer {

    override val statistics = RenderStats()
    private val queue = RenderQueue(statistics)
    private val programs = mutableMapOf<Int, ShaderInstance>()
    private val instanceFormat by lazy(LazyThreadSafetyMode.NONE) { InstanceFormat.TRANSFORM_COLOR }
    private var instances: InstanceBuffer? = null
    private var view = Matrix4.IDENTITY
    private var destination: RenderTarget? = null
    private var recording = false
    private var closed = false

    override fun begin(viewProjection: Matrix4, target: RenderTarget?) {
        check(!closed && !recording) { "Renderer closed or already recording" }
        view = viewProjection
        destination = target
        statistics.submitted = 0
        statistics.culled = 0
        statistics.draws = 0
        statistics.instances = 0
        recording = true
    }

    override fun draw(mesh: Mesh, material: Material, transform: Matrix4, tint: Color) {
        check(recording) { "Call renderer.begin(camera) before draw" }
        queue.add(view, mesh, material, transform, tint)
    }

    override fun cancel() {
        recording = false
        destination = null
        queue.clear()
    }

    override fun end() {
        check(recording)
        try {
            context.beginScopedPass(setOf(0)).use {
                destination?.let { target ->
                    context.bindTarget(target)
                    context.setViewport(0, 0, target.width, target.height)
                }
                val commands = queue.sorted()
                var first = 0
                while (first < commands.size) {
                    var end = first + 1
                    while (end < commands.size && commands[first].compatible(commands[end])) {
                        end++
                    }
                    submit(commands, first, end)
                    first = end
                }
            }
        } finally {
            cancel()
        }
    }

    private fun submit(commands: List<Command>, first: Int, end: Int) {
        val command = commands[first]
        val material = command.material
        material.requireOpen()
        context.setBlend(if (material.transparent) BlendState.STRAIGHT_ALPHA else BlendState.DISABLED)
        context.setDepth(DepthState(testEnabled = true, writeEnabled = !material.transparent))
        context.setCull(when {
            material.doubleSided -> CullMode.NONE
            command.mirrored -> CullMode.FRONT
            else -> CullMode.BACK
        })

        val limits = context.device.capabilities.geometry
        val location = if (end - first > 1 && instancing && limits.instancing) {
            command.mesh.layout.batchLocation(instanceFormat, limits, end - first, limits.minVertexStrideAlignment)
        } else -1
        val batch = location >= 0
        val texture = material.texture
        val shader = unlit(if (batch) location else 0, texture != null)
        shader.bind()
        shader.setUniform("viewProjection", view)
        if (texture != null) {
            context.bindTexture(texture)
            context.bindSampler(null)
            shader.setUniform("albedo", 0)
        }

        if (batch) {
            val stream = stream(end - first)
            stream.update {
                for (i in first until end) {
                    add(commands[i].transform, commands[i].tint)
                }
            }
            context.drawer.draw(command.mesh, instances = stream)
            statistics.draws++
            statistics.instances += stream.count
        } else {
            for (i in first until end) {
                val entry = commands[i]
                shader.setUniform("model", entry.transform)
                shader.setUniform("color", entry.tint.vector())
                context.drawer.draw(entry.mesh)
                statistics.draws++
            }
        }
        shader.unbind()
    }

    private fun stream(size: Int): InstanceBuffer {
        instances?.let { if (it.capacity >= size) return it }
        val next = InstanceBuffer.create(instanceFormat, size, MemoryUsage.STREAM, context.device)
        instances?.cleanup()
        instances = next
        return next
    }

    private fun unlit(location: Int, texture: Boolean): ShaderInstance {
        val key = location * 2 + if (texture) 1 else 0
        return programs.getOrPut(key) {
            val vertex = """
                #version 410
                layout(location = 0) in vec3 position;
                ${if (texture) "layout(location = 1) in vec2 uv;" else ""}
                ${if (location == 0) "uniform" else "layout(location = $location) in"} mat4 model;
                ${if (location == 0) "uniform" else "layout(location = ${location + 4}) in"} vec4 color;
                uniform mat4 viewProjection;
                out vec4 tint;
                out vec2 texCoord;

                void main() {
                    gl_Position = viewProjection * model * vec4(position, 1.0);
                    tint = color;
                    texCoord = ${if (texture) "uv" else "vec2(0.0)"};
                }
            """
            val fragment = """
                #version 410
                ${if (texture) "uniform sampler2D albedo;" else ""}
                in vec4 tint;
                in vec2 texCoord;
                out vec4 result;

                void main() {
                    result = tint${if (texture) " * texture(albedo, texCoord)" else ""};
                }
            """
            program(vertex, fragment, embedded)
        }
    }

    private fun Color.vector() = Vector4F(red / CHANNEL_MAX, green / CHANNEL_MAX, blue / CHANNEL_MAX, alpha.toFloat())

    override fun close() {
        cancel()
        instances?.cleanup()
        instances = null
        programs.values.forEach { it.cleanup() }
        programs.clear()
        closed = true
    }
}
