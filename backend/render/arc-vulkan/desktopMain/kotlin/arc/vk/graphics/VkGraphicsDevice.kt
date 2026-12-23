package arc.vk.graphics

import arc.graphics.Attachment
import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.StorageImage
import arc.graphics.AbstractGraphicsDevice
import arc.graphics.BufferDescription
import arc.graphics.GraphicsBuffer
import arc.graphics.SamplerDescription
import arc.graphics.TextureSampling
import arc.vk.texture.VkTexture
import java.nio.ByteBuffer

internal class VkGraphicsDevice(val context: VkRenderContext) : AbstractGraphicsDevice(context) {

    override fun createGpuTimer(capacity: Int): arc.graphics.GpuTimer {
        checkCurrent()
        check(capabilities.timestamps)
        return VkGpuTimer(capacity)
    }

    override fun createSurfaceProgram(stages: arc.graphics.SurfaceStages, data: arc.graphics.SurfaceData): arc.graphics.SurfaceProgram {
        checkCurrent()
        return VkSurfaceProgram(stages, data)
    }

    override fun checkCurrent() {
        context.gpu.checkThread()
        super.checkCurrent()
    }

    override fun allocateTexture(width: Int, height: Int, rgba: ByteArray) =
        VkTexture(width, height, ByteBuffer.wrap(rgba), repeat = false)

    override fun createSampler(description: SamplerDescription): VkTextureSampler {
        checkCurrent()
        return VkTextureSampler(description.filtering, description.repeat)
    }

    override fun allocateSampler(sampling: TextureSampling) = VkTextureSampler(sampling)

    override fun allocateTarget(description: Attachment) = VkRenderTarget(description)

    override fun createComputePipeline(source: String, bindings: List<ComputeBinding>, words: Int): ComputePipeline {
        checkCurrent()
        require(capabilities.compute && bindings.isNotEmpty())
        require(bindings.none { it.image } || capabilities.storageImages)
        return VkComputePipeline(source, bindings.toList(), words)
    }

    override fun createStorageImage(width: Int, height: Int): StorageImage {
        checkCurrent()
        require(capabilities.storageImages)
        return VkStorageImage(width, height)
    }

    override fun allocate(description: BufferDescription): GraphicsBuffer {
        val gpu = context.gpu
        gpu.checkThread()
        return VkGraphicsBuffer(this, description).also(gpu::track)
    }
}
