package arc.lighting

import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.SampledImage
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.TextureSampling
import arc.graphics.storeColumns
import arc.graphics.vertex.Mesh
import arc.renderer.program
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F

/**
 * Build a conservative light list per screen tile or frustum cell.
 * Supply the opaque depth prepass from the same camera and a viewport starting at (0, 0).
 * A full list falls back to evaluating all lights in that cell, without a host-side wait.
 */
@Suppress("MagicNumber") // Indices describe the packed light grid consumed by the shader.
class LightGrid(
    private val context: RenderContext,
    private val request: LightingRequest,
    val width: Int,
    val height: Int,
    private val maxLights: Int
) : AutoCloseable {

    private val device = context.device
    val plan = request.select(device.capabilities, width, height, maxLights)
    private val x = tiles(width)
    private val y = tiles(height)
    private val z = if (plan.technique == LightingTechnique.CLUSTERED) request.slices else 1
    val cells = x * y * z

    init {
        require(plan.technique == LightingTechnique.CLUSTERED || plan.technique == LightingTechnique.FORWARD_PLUS) { plan.reason }
    }

    private val lifetime = DriverLifetime()
    private val words = IntArray(22)
    private val previous = arrayOfNulls<Light>(maxLights)
    private val ordered = ArrayList<Light>(maxLights)
    private val records = lifetime.acquire {
        val bytes = maxOf(1, maxLights).toLong() * ForwardLights.STRIDE
        device.createBuffer(BufferDescription(bytes, setOf(BufferUsage.STORAGE), MemoryUsage.DYNAMIC))
    }
    val lists = lifetime.acquire {
        val bytes = cells.toLong() * (request.capacity + HEADER) * Int.SIZE_BYTES
        device.createBuffer(BufferDescription(bytes, setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
    }
    private val nearest = lifetime.acquire { device.createSampler(TextureSampling.NEAREST) }
    private val kernel = lifetime.acquire {
        val bindings = listOf(
            ComputeBinding(StorageAccess.READ),
            ComputeBinding(StorageAccess.WRITE),
            ComputeBinding(StorageAccess.READ, sampled = true)
        )
        device.createComputePipeline(BUILD_GRID, bindings, words.size)
    }
    private val shader = lifetime.acquire { program(SURFACE_VERTEX, gridFragment(), false) }
    private val surfaces = lifetime.acquire { Surfaces(context) }
    private var prepared: GridView? = null
    private var directional = 0
    private var initialized = false
    var uploadedBytes = 0
        private set

    private fun order(scene: Lighting) {
        require(scene.lights.size <= maxLights)
        ordered.clear()
        for (light in scene.lights) {
            if (light is Directional) ordered.add(light)
        }
        directional = ordered.size
        for (light in scene.lights) {
            if (light !is Directional) ordered.add(light)
        }
    }

    private fun upload(scene: Lighting) {
        order(scene)
        var first = 0
        var end = ordered.size
        if (initialized) {
            while (first < end && ordered[first] == previous[first]) {
                first++
            }
            while (first < end && ordered[end - 1] == previous[end - 1]) {
                end--
            }
        }
        uploadedBytes = if (initialized) (end - first) * ForwardLights.STRIDE else records.size.toInt()
        if (uploadedBytes == 0) return

        val data = BufferFactory.Default.allocate(uploadedBytes, ByteOrder.LITTLE_ENDIAN)
        try {
            for (i in first until end) {
                data.putLight(ordered[i])
            }
            while (data.remaining() > 0) {
                data.writeFloat(0f)
            }
            data.position(0)
            records.write(data, first.toLong() * ForwardLights.STRIDE)
            for (i in first until end) {
                previous[i] = ordered[i]
            }
            initialized = true
        } finally {
            data.freeNativeMemory()
        }
    }

    fun prepare(scene: Lighting, view: GridView, depth: RenderTarget) {
        require(depth.width == width && depth.height == height)
        prepared = null
        upload(scene)
        view.camera.storeColumns(words)
        words[16] = view.near.toBits()
        words[17] = view.far.toBits()
        words[18] = request.capacity
        words[19] = ordered.size
        words[20] = directional
        words[21] = if (view.perspective) 1 else 0
        val image = SampledImage(checkNotNull(depth.depthTexture), nearest)
        kernel.dispatch(listOf(StorageBuffer(BufferRange(records)), StorageBuffer(BufferRange(lists)), image), x, y, z, words)
        prepared = view
    }

    fun render(debug: Boolean = false, reference: Boolean = false, block: LightGrid.() -> Unit) {
        val view = checkNotNull(prepared) { "Prepare light lists before drawing" }
        context.beginScopedPass(setOf(0, 1)).use {
            context.enableDepthTest()
            shader.bind()
            shader.bindStorage("Records", records)
            shader.bindStorage("Grid", lists)
            shader.setUniform("camera", view.camera)
            shader.setUniform("eye", view.eye)
            shader.setUniform("normalMap", 0)
            shader.setUniform("baseMap", 1)
            shader.setUniform("lightCount", ordered.size)
            shader.setUniform("directional", directional)
            shader.setUniform("gridShape", Vector4F(x.toFloat(), y.toFloat(), z.toFloat(), request.capacity.toFloat()))
            shader.setUniform("gridRange", Vector3F(view.near, view.far, if (view.perspective) 1f else 0f))
            shader.setUniform("reference", if (reference) 1 else 0)
            shader.setUniform("debugGrid", if (debug) 1 else 0)
            block()
            shader.unbind()
        }
    }

    fun draw(mesh: Mesh, surface: PbrMaterial, model: Matrix4, opacity: Float = 1f) {
        context.setOpacity(shader, opacity)
        surfaces.draw(shader, mesh, surface, model)
    }

    override fun close() {
        lifetime.close()
    }
}
