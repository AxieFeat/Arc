package arc.samples

import arc.Application
import arc.ArcRuntime
import arc.DriverLifetime
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GraphicsBuffer
import arc.graphics.MemoryUsage
import arc.graphics.RgbaImage
import arc.graphics.vertex.IndexBuffer
import arc.graphics.vertex.IndexType
import arc.shader.ShaderInstance
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import com.ditchoom.buffer.PlatformBuffer

internal class GeometrySample(
    private val application: Application,
    private val captureBeforeSwap: Boolean,
    private val save: (String, RgbaImage) -> Unit
) : AutoCloseable {

    private var lifetime = DriverLifetime()
    val embedded get() = captureBeforeSwap
    val context = application.renderContext
    val device = context.device
    val stats = device.statistics
    val width get() = application.window.width
    val height get() = application.window.height
    private val textureUnits = (0 until minOf(device.capabilities.maxTextureUnits, SAMPLE_UNITS)).toSet()
    val aspect get() = application.window.width.toFloat() / application.window.height
    val indexed = "indices" in ArcRuntime.enabledFeatures
    val instancing = "instancing" in ArcRuntime.enabledFeatures
    val report = mutableMapOf<String, String>()

    init {
        stats.enabled = true
        stats.reset()
        report["geometry"] = device.capabilities.geometry.toString()
        report["enabled"] = ArcRuntime.enabledFeatures.joinToString()
    }

    /**
     * Close every resource of the previous path before allocating its replacement.
     *
     * @param T Type returned by the scoped operation.
     * @param block Operations to perform within this scope.
     *
     * @return Result of the operation performed in the temporary scope.
     */
    fun <T> scoped(block: () -> T): T {
        val parent = lifetime
        return DriverLifetime().use { child ->
            lifetime = child
            try {
                block()
            } finally {
                lifetime = parent
            }
        }
    }

    fun <T : AutoCloseable> own(value: T): T {
        lifetime.defer { value.close() }
        return value
    }

    fun shader(vertex: String, fragment: String): ShaderInstance {
        val shader = own(ShaderInstance.of(vertex.sampleShader(captureBeforeSwap), fragment.sampleShader(captureBeforeSwap)))
        shader.compileShaders()
        return shader
    }

    fun buffer(size: Int, memory: MemoryUsage, vararg usage: BufferUsage): GraphicsBuffer {
        return own(device.createBuffer(BufferDescription(size.toLong(), usage.toSet(), memory)))
    }

    fun indices(values: IntArray, type: IndexType, first: Int = 0, baseVertex: Int = 0): IndexBuffer {
        val size = (first + values.size) * type.bytes
        val storage = buffer(size, MemoryUsage.STATIC, BufferUsage.INDEX)
        packed(size) { data ->
            for (i in values.indices) {
                val offset = (first + i) * type.bytes
                if (type == IndexType.UINT16) data[offset] = values[i].toShort() else data[offset] = values[i]
            }
            storage.write(data)
        }
        return IndexBuffer(BufferRange(storage), type, values.size, first, baseVertex)
    }

    fun render(name: String, submitted: () -> Unit = {}, draw: () -> Unit): RgbaImage {
        val image = application.renderAndCapture(captureBeforeSwap, submitted) {
            context.beginScopedPass(textureUnits).use {
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                draw()
            }
        }
        save(name, image)
        return image
    }

    override fun close() {
        stats.enabled = false
        lifetime.close()
    }
}

internal inline fun Application.renderAndCapture(
    beforeSwap: Boolean,
    submitted: () -> Unit = {},
    draw: () -> Unit
): RgbaImage {
    val backBuffer: RgbaImage?
    renderContext.beginFrame()
    try {
        draw()
        backBuffer = if (beforeSwap) captureFrame() else null
    } finally {
        renderContext.endFrame()
    }

    submitted()
    return backBuffer ?: captureFrame()
}

internal inline fun packed(size: Int, block: (PlatformBuffer) -> Unit) {
    val data = BufferFactory.Default.allocate(size, ByteOrder.LITTLE_ENDIAN)
    try {
        block(data)
    } finally {
        data.freeNativeMemory()
    }
}

private const val SAMPLE_UNITS = 8
