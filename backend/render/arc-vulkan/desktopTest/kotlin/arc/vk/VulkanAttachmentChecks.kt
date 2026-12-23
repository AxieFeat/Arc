package arc.vk

import arc.DriverLifetime
import arc.graphics.Attachment
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.MemoryUsage
import arc.graphics.RenderContext
import arc.graphics.SampledImage
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.TextureSampling
import org.junit.jupiter.api.Assertions.assertArrayEquals

internal object VulkanAttachmentChecks {

    private const val OUTPUTS = 4
    private const val KERNEL = """
        #version 450
        layout(local_size_x = 1) in;
        layout(binding = 0) uniform sampler2D source;
        layout(std430, binding = 1) writeonly buffer Pixel { uint color; };
        void main() { color = packUnorm4x8(texelFetch(source, ivec2(0), 0)); }
    """

    fun verifyAttachmentTransitions(context: RenderContext) {
        if (!context.capabilities.compute || context.capabilities.textures.maxColors < OUTPUTS) return
        val device = context.device
        DriverLifetime().use { lifetime ->
            val target = lifetime.acquire { device.createRenderTarget(Attachment(8, 8, depthStencil = true, colors = OUTPUTS)) }
            val bindings = listOf(ComputeBinding(StorageAccess.READ, sampled = true), ComputeBinding(StorageAccess.WRITE))
            val pipeline = lifetime.acquire { device.createComputePipeline(KERNEL, bindings) }
            val sampler = lifetime.acquire { context.createSampler(TextureSampling.NEAREST) }
            val bytes = Int.SIZE_BYTES.toLong()
            val pixel = lifetime.acquire {
                device.createBuffer(BufferDescription(bytes, setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
            }
            val read = lifetime.acquire {
                device.createBuffer(BufferDescription((1 + 2 * OUTPUTS) * bytes, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
            }
            val output = StorageBuffer(BufferRange(pixel))
            var offset = 0L
            fun sample(index: Int) {
                pipeline.dispatch(listOf(SampledImage(target.colorTexture(index), sampler), output), 1)
                pixel.copyTo(read, bytes, destinationOffset = offset)
                offset += bytes
            }
            context.beginFrame()
            try {
                context.bindTarget(target)
                context.clearTarget(1f, 0f, 0f, 1f, depth = true)
                context.bindTarget(null)
                sample(0)
                // Only the first color is in a sampled layout on the second pass; all colors are on the third.
                context.bindTarget(target)
                context.clearTarget(0f, 1f, 0f, 1f, depth = true)
                context.bindTarget(null)
                repeat(OUTPUTS, ::sample)
                context.bindTarget(target)
                context.clearTarget(0f, 0f, 1f, 1f, depth = true)
                context.bindTarget(null)
                repeat(OUTPUTS, ::sample)
            } finally {
                context.endFrame()
            }
            val colors = listOf(byteArrayOf(-1, 0, 0, -1)) + List(OUTPUTS) { byteArrayOf(0, -1, 0, -1) } +
                    List(OUTPUTS) { byteArrayOf(0, 0, -1, -1) }
            assertArrayEquals(colors.fold(byteArrayOf(), ByteArray::plus), read.read())
        }
    }
}
