package arc.graphics

import arc.texture.Texture
import arc.util.pattern.Cleanable
import com.ditchoom.buffer.PlatformBuffer

/**
 * Resource creation belongs to one generation of a graphics context.
 * Record copies inside a drawable frame. A later draw observes earlier writes and copies,
 * even when a buffer is released before submission.
 */
interface GraphicsDevice : ContextResource {

    /**
     * Operations enabled by this device and implemented by the driver.
     */
    val capabilities: RenderCapabilities

    /**
     * Optional instrumentation owned by the device.
     */
    val statistics: GraphicsStatistics

    /**
     * Allocate uninitialized storage after checking all requested usages.
     */
    fun createBuffer(description: BufferDescription): GraphicsBuffer

    /** Compile a compute module for the selected driver, with [words] 32-bit constants. */
    fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int = 0): ComputePipeline =
        throw UnsupportedOperationException("Compute unavailable")

    /** Allocate timestamp pairs when the selected queue supports timing. */
    fun createGpuTimer(capacity: Int): GpuTimer = throw UnsupportedOperationException("GPU timestamps unavailable")

    /** Create a procedural surface program using the current shader profile. */
    fun createSurfaceProgram(stages: SurfaceStages, data: SurfaceData): SurfaceProgram =
        throw UnsupportedOperationException("Procedural surface stages unavailable")

    /** Create uninitialized storage for a kernel, writable before sampling. */
    fun createStorageImage(width: Int, height: Int): StorageImage =
        throw UnsupportedOperationException("Storage images unavailable")

    /**
     * Upload a tightly packed RGBA8 image.
     */
    fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture

    /**
     * Create a sampler independent of the image storage.
     */
    fun createSampler(sampling: TextureSampling): TextureSampler

    /** Create a sampler with explicit addressing. */
    fun createSampler(description: SamplerDescription): TextureSampler {
        require(!description.repeat) { "Repeating samplers are unavailable" }
        return createSampler(description.filtering)
    }

    /**
     * Create an offscreen color target with optional depth and stencil.
     */
    fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean = false): RenderTarget

    /** Allocate an explicit configuration. Use [Attachment.supportedBy] for automatic fallback. */
    fun createRenderTarget(description: Attachment): RenderTarget {
        require(description == Attachment(description.width, description.height, description.depthStencil))
        return createRenderTarget(description.width, description.height, description.depthStencil)
    }
}

/**
 * Counters for device buffers and geometry submitted through the drawer.
 */
class GraphicsStatistics {

    /**
     * Enable accumulation. Disabled by default.
     */
    var enabled = false

    /**
     * Geometry commands submitted since the last reset.
     */
    var draws = 0L
        private set

    /**
     * Total instances across submitted geometry commands.
     */
    var instances = 0L
        private set

    /**
     * Number of nonempty writes through [GraphicsBuffer].
     */
    var uploads = 0L
        private set

    /**
     * Total user bytes written, excluding device copies.
     */
    var uploadBytes = 0L
        private set

    /**
     * New vertex arrays or graphics pipelines built for mesh commands.
     */
    var geometryCacheMisses = 0L
        private set

    /**
     * Start a new measurement interval without changing [enabled].
     */
    fun reset() {
        draws = 0
        instances = 0
        uploads = 0
        uploadBytes = 0
        geometryCacheMisses = 0
    }

    /**
     * Count a successful native cache insertion.
     */
    fun recordGeometryCacheMiss() {
        if (enabled) geometryCacheMisses++
    }

    /**
     * Count a submitted draw with [count] instances.
     */
    fun recordDraw(count: Int) {
        if (!enabled) return
        draws++
        instances += count
    }

    /**
     * Count one successful upload of [bytes] bytes.
     */
    fun recordUpload(bytes: Int) {
        if (!enabled) return
        uploads++
        uploadBytes += bytes
    }
}

/**
 * Limits include the restrictions of the active implementation and its host address space.
 */
data class GeometryCapabilities(

    /**
     * Maximum addressable byte size of one buffer.
     */
    val maxBufferSize: Long = 0,

    /**
     * Number of simultaneous vertex streams.
     */
    val maxVertexBindings: Int = 0,

    /**
     * Number of available shader input locations.
     */
    val maxVertexAttributes: Int = 0,

    /**
     * Maximum distance in bytes between consecutive records.
     */
    val maxVertexStride: Int = 0,

    /**
     * Maximum byte offset inside one record.
     */
    val maxAttributeOffset: Int = 0,

    /**
     * Both unsigned index types are available.
     */
    val indexed: Boolean = false,

    /**
     * Vertex streams may advance once per instance.
     */
    val instancing: Boolean = false,

    /**
     * Indexed draws support a signed base vertex.
     */
    val baseVertex: Boolean = false,

    /**
     * The selected instance interval may start at a nonzero record.
     */
    val firstInstance: Boolean = false,

    /**
     * Fence-backed transfer destinations are available.
     */
    val readback: Boolean = false,

    /** Maximum records per indexed indirect draw, zero when unavailable. */
    val maxIndirectDraws: Int = 0,

    /** A device buffer may supply the draw count. */
    val indirectCount: Boolean = false,

    /** Indirect records may select a nonzero first instance. */
    val indirectFirstInstance: Boolean = false
)

/**
 * Access requested at allocation. Unsupported combinations fail before allocation.
 */
enum class BufferUsage {

    /**
     * Read a vertex or instance stream.
     */
    VERTEX,

    /**
     * Read unsigned indices.
     */
    INDEX,

    /**
     * Read uniform data.
     */
    UNIFORM,

    /**
     * Access shader storage.
     */
    STORAGE,

    /**
     * Read indirect command arguments.
     */
    INDIRECT,

    /**
     * Copy bytes from this buffer.
     */
    TRANSFER_SOURCE,

    /**
     * Copy bytes into this buffer.
     */
    TRANSFER_DESTINATION,

    /**
     * Use as input to acceleration structure construction.
     */
    ACCELERATION_STRUCTURE_INPUT
}

/**
 * Expected update pattern. Physical placement is selected by the driver.
 */
enum class MemoryUsage {

    /**
     * Infrequent uploads, repeated GPU reads.
     */
    STATIC,

    /**
     * Mutable data with partial updates.
     */
    DYNAMIC,

    /**
     * Frequent replacement of the full allocation.
     */
    STREAM,

    /**
     * Device writes followed by synchronized CPU reads.
     */
    READBACK
}

/**
 * Allocation request.
 * @property size Capacity in bytes.
 * @property usage Required access modes.
 * @property memoryUsage Expected access pattern.
 */
data class BufferDescription(
    val size: Long,
    val usage: Set<BufferUsage>,
    val memoryUsage: MemoryUsage = MemoryUsage.STATIC
)

/**
 * All offsets and sizes are in bytes. Uploads read from the current input position without advancing it.
 * A readback buffer accepts copies only. Call [read] after submitting the frame to wait for completion.
 */
interface GraphicsBuffer : ContextResource, Cleanable {

    /**
     * Creating device. Copies across devices are forbidden.
     */
    val device: GraphicsDevice

    /** Allocation capacity in bytes. */
    val size: Long

    /** Access enabled for this allocation. */
    val usage: Set<BufferUsage>

    /** Update pattern supplied at creation. */
    val memoryUsage: MemoryUsage

    /**
     * Poll for completion of the most recent readback without waiting.
     */
    val isReady: Boolean

    /**
     * Publish [bytes] active source bytes at [offset].
     */
    fun write(data: PlatformBuffer, offset: Long = 0, bytes: Int = data.remaining())

    /**
     * Record a transfer. Overlapping ranges in the same allocation are invalid.
     */
    fun copyTo(destination: GraphicsBuffer, bytes: Long, sourceOffset: Long = 0, destinationOffset: Long = 0)

    /**
     * Wait for the submitted copy and return the selected initialized bytes.
     */
    fun read(offset: Long = 0, bytes: Int = (size - offset).toInt()): ByteArray

    /**
     * Reject a closed allocation, an invalid range or a gap in its initialized data.
     */
    fun requireInitialized(offset: Long, bytes: Long)
}

/**
 * A borrowed slice. Closing a view never transfers ownership of its backing storage.
 * @property buffer Backing allocation.
 * @property offset Byte offset of the slice.
 * @property size Capacity of the slice in bytes.
 */
data class BufferRange(val buffer: GraphicsBuffer, val offset: Long = 0, val size: Long = buffer.size - offset) {

    init {
        require(offset >= 0 && size >= 0 && offset <= buffer.size - size) { "Buffer range exceeds ${buffer.size} bytes" }
    }
}
