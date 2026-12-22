package arc.graphics

import arc.texture.Texture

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
     *
     * @param description Resource layout and creation options.
     *
     * @return Owned buffer with the requested layout and usage.
     */
    fun createBuffer(description: BufferDescription): GraphicsBuffer

    /**
     * Compile a compute module for the selected driver, with [words] 32-bit constants.
     *
     * @param source Source code of the compute shader.
     * @param bindings Resource slots in shader binding order.
     * @param words Number of 32-bit words reserved for constants.
     *
     * @return Compiled pipeline for compute dispatches.
     */
    fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int = 0): ComputePipeline =
        throw UnsupportedOperationException("Compute unavailable")

    /**
     * Compile a kernel with its binding layout declared in shader slot order. No backend call is
     * made if the declarations fail. Capability checks and allocation use the same path as the
     * list-based overload.
     *
     * ```kotlin
     * val kernel = device.createComputePipeline(source, words = 1) {
     *     storageBuffer(StorageAccess.READ)
     *     sampledTexture()
     *     storageBuffer(StorageAccess.WRITE)
     * }
     * ```
     *
     * @param source Shader source or a resource path accepted by the selected driver.
     * @param words Nonnegative count of 32-bit constants. Their byte size must fit an Int and the backend limit.
     * @param configure Ordered buffer, storage-image and sampled-texture slots.
     * @return Owned compute pipeline with a snapshot of the declared layout.
     */
    fun createComputePipeline(source: String, words: Int = 0, configure: ComputeBindings.() -> Unit): ComputePipeline {
        require(words in 0..Int.MAX_VALUE / Int.SIZE_BYTES) { "Invalid compute constant word count: $words" }
        return createComputePipeline(source, computeBindings(configure), words)
    }

    /**
     * Allocate timestamp pairs when the selected queue supports timing.
     *
     * @param capacity Maximum number of entries to reserve.
     *
     * @return Timer for measuring submitted GPU work.
     */
    fun createGpuTimer(capacity: Int): GpuTimer = throw UnsupportedOperationException("GPU timestamps unavailable")

    /**
     * Create a procedural surface program using the current shader profile.
     *
     * @param stages Shader stages defining the procedural surface.
     * @param data Input data consumed by the procedural surface.
     *
     * @return Program implementing the requested surface stages.
     */
    fun createSurfaceProgram(stages: SurfaceStages, data: SurfaceData): SurfaceProgram =
        throw UnsupportedOperationException("Procedural surface stages unavailable")

    /**
     * Create uninitialized storage for a kernel, writable before sampling.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     *
     * @return Writable image for shader access.
     */
    fun createStorageImage(width: Int, height: Int): StorageImage =
        throw UnsupportedOperationException("Storage images unavailable")

    /**
     * Upload a tightly packed RGBA8 image.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param rgba Pixels in red, green, blue and alpha order.
     *
     * @return Owned texture initialized from the supplied RGBA8 data.
     */
    fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture

    /**
     * Create a sampler independent of the image storage.
     *
     * @param sampling Filtering and wrapping options.
     *
     * @return Owned sampler implementing the requested sampling state.
     */
    fun createSampler(sampling: TextureSampling): TextureSampler

    /**
     * Create a sampler with explicit addressing.
     *
     * @param description Resource layout and creation options.
     *
     * @return Owned sampler implementing the requested sampling state.
     */
    fun createSampler(description: SamplerDescription): TextureSampler {
        require(!description.repeat) { "Repeating samplers are unavailable" }
        return createSampler(description.filtering)
    }

    /**
     * Create an offscreen color target with optional depth and stencil.
     *
     * @param width Width in pixels.
     * @param height Height in pixels.
     * @param depthStencil Whether to allocate a depth and stencil attachment.
     *
     * @return Owned target and its attachments.
     */
    fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean = false): RenderTarget

    /**
     * Allocate an explicit configuration. Use [Attachment.supportedBy] for automatic fallback.
     *
     * @param description Resource layout and creation options.
     *
     * @return Owned target and its attachments.
     */
    fun createRenderTarget(description: Attachment): RenderTarget {
        require(description == Attachment(description.width, description.height, description.depthStencil))
        return createRenderTarget(description.width, description.height, description.depthStencil)
    }
}
