package arc.vk

import arc.DriverLifetime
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

internal object VulkanImageChecks {

    private const val RESULT_BYTES = 2L * Int.SIZE_BYTES
    private const val SEED = """
        #version 450
        layout(local_size_x = 1) in;
        layout(rgba8, binding = 0) writeonly uniform image2D target;
        void main() {
            imageStore(target, ivec2(0), vec4(1, 0, 0, 1));
            imageStore(target, ivec2(1, 0), vec4(0, 1, 1, 1));
        }
    """

    fun verifyComputeImageAliases(context: RenderContext) {
        if (!context.capabilities.compute || !context.capabilities.storageImages) return
        val device = context.device
        DriverLifetime().use { lifetime ->
            val write = ComputeBinding(StorageAccess.WRITE, image = true)
            val read = ComputeBinding(StorageAccess.READ, image = true)
            val sample = ComputeBinding(StorageAccess.READ, sampled = true)
            val output = ComputeBinding(StorageAccess.WRITE)
            val seed = lifetime.acquire { device.createComputePipeline(SEED, listOf(write)) }
            val forward = lifetime.acquire { device.createComputePipeline(readKernel(0, 1), listOf(sample, read, output)) }
            val reverse = lifetime.acquire { device.createComputePipeline(readKernel(1, 0), listOf(read, sample, output)) }
            val image = lifetime.acquire { device.createStorageImage(2, 1) }
            val texture = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, 0, -1, -1)) }
            val sampler = lifetime.acquire { context.createSampler(TextureSampling.NEAREST) }
            val target = lifetime.acquire {
                device.createBuffer(BufferDescription(RESULT_BYTES, setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
            }
            val captured = lifetime.acquire {
                device.createBuffer(BufferDescription(3 * RESULT_BYTES, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
            }
            val colors = StorageBuffer(BufferRange(target))
            val alias = SampledImage(image, sampler)
            context.beginFrame()
            try {
                seed.dispatch(listOf(image), 1)
                // First-use upload of a separate sampled texture, then two read-only views of the same image.
                forward.dispatch(listOf(SampledImage(texture, sampler), image, colors), 1)
                target.copyTo(captured, RESULT_BYTES)
                forward.dispatch(listOf(alias, image, colors), 1)
                target.copyTo(captured, RESULT_BYTES, destinationOffset = RESULT_BYTES)
                reverse.dispatch(listOf(image, alias, colors), 1)
                target.copyTo(captured, RESULT_BYTES, destinationOffset = 2 * RESULT_BYTES)
            } finally {
                context.endFrame()
            }
            val red = byteArrayOf(-1, 0, 0, -1)
            val cyan = byteArrayOf(0, -1, -1, -1)
            val blue = byteArrayOf(0, 0, -1, -1)
            assertArrayEquals(blue + cyan + red + cyan + red + cyan, captured.read())
        }
    }

    private fun readKernel(sampled: Int, storage: Int) = """
        #version 450
        layout(local_size_x = 1) in;
        layout(binding = $sampled) uniform sampler2D sampledImage;
        layout(rgba8, binding = $storage) readonly uniform image2D storageImage;
        layout(std430, binding = 2) writeonly buffer Colors { uint sampledColor; uint loadedColor; };
        void main() {
            sampledColor = packUnorm4x8(texelFetch(sampledImage, ivec2(0), 0));
            loadedColor = packUnorm4x8(imageLoad(storageImage, ivec2(1, 0)));
        }
    """.trimIndent()
}
