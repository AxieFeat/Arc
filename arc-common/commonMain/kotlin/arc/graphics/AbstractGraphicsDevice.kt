package arc.graphics

import arc.texture.Texture

abstract class AbstractGraphicsDevice(private val context: RenderContext) : GraphicsDevice {

    final override val resourceGeneration = context.resourceGeneration
    final override val statistics = GraphicsStatistics()
    final override val capabilities get() = context.capabilities

    open fun checkCurrent() {
        check(context.resourceGeneration == resourceGeneration && context.device === this) { "Graphics device is no longer active" }
    }

    final override fun createBuffer(description: BufferDescription): GraphicsBuffer {
        checkCurrent()
        val limits = capabilities.geometry
        val maxSize = minOf(Int.MAX_VALUE.toLong(), limits.maxBufferSize)
        require(description.size in 1..maxSize) { "Buffer size must be in 1..$maxSize" }
        val usage = buildSet { addAll(description.usage) }
        require(usage.isNotEmpty()) { "Buffer usage is empty" }
        require(usage.all {
                it in SUPPORTED || it == BufferUsage.STORAGE && capabilities.compute ||
                        it == BufferUsage.INDIRECT && limits.maxIndirectDraws > 0 ||
                        it == BufferUsage.ACCELERATION_STRUCTURE_INPUT && capabilities.accelerationStructures
            }) {
            "Unsupported buffer usage: ${usage - SUPPORTED}"
        }
        if (description.memoryUsage == MemoryUsage.READBACK) {
            require(limits.readback && usage == setOf(BufferUsage.TRANSFER_DESTINATION)) {
                "READBACK requires a transfer destination without other usages"
            }
        }
        return allocate(description.copy(usage = usage))
    }

    protected abstract fun allocate(description: BufferDescription): GraphicsBuffer

    final override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture {
        checkCurrent()
        return allocateTexture(width, height, rgba)
    }

    final override fun createSampler(sampling: TextureSampling): TextureSampler {
        checkCurrent()
        return allocateSampler(sampling)
    }

    final override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget {
        checkCurrent()
        return createRenderTarget(Attachment(width, height, depthStencil))
    }

    final override fun createRenderTarget(description: Attachment): RenderTarget {
        checkCurrent()
        require(description.supportedBy(capabilities.textures) == description) { "Unsupported attachments: $description" }
        return allocateTarget(description)
    }

    protected abstract fun allocateTexture(width: Int, height: Int, rgba: ByteArray): Texture
    protected abstract fun allocateSampler(sampling: TextureSampling): TextureSampler
    protected abstract fun allocateTarget(description: Attachment): RenderTarget

    companion object {

        private val SUPPORTED = setOf(
            BufferUsage.VERTEX, BufferUsage.INDEX, BufferUsage.TRANSFER_SOURCE, BufferUsage.TRANSFER_DESTINATION
        )
    }
}
