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
import com.ditchoom.buffer.BufferFactory
import com.ditchoom.buffer.ByteOrder
import com.ditchoom.buffer.Default
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertThrows

@Suppress("MagicNumber") // Each group checks one descriptor field against an independently encoded pixel.
internal object VulkanComputeChecks {

    private const val FRAMES = 3
    private const val GROUPS = 8
    private const val REPEATS = 4
    private const val RESULT_BYTES = FRAMES * GROUPS * Int.SIZE_BYTES
    private const val KERNEL = """
        #version 450
        layout(local_size_x = 1) in;
        layout(binding = 0) uniform sampler2D source;
        layout(std430, binding = 1) readonly buffer Words { uint words[]; };
        layout(std430, binding = 2) writeonly buffer Pixel { uint rgba; };
        layout(push_constant) uniform Params { uint iteration; };
        void main() {
            uint filtered = textureLod(source, vec2(0.35, 0.5), 0).b > 0.05 ? 255u : 0u;
            rgba = 0xff000000u | ((uint(words.length()) + iteration) << 16u) | (words[0] << 8u) | filtered;
        }
    """

    fun verifyComputeDescriptors(context: RenderContext) {
        if (!context.capabilities.compute || context.capabilities.maxStorageBuffers < 2) return
        DriverLifetime().use { lifetime ->
            val inputs = Inputs(context, lifetime)
            repeat(FRAMES) { frame ->
                context.beginFrame()
                try {
                    inputs.record(frame)
                } finally {
                    context.endFrame()
                }
            }
            inputs.verify()
        }
    }

    private class Inputs(context: RenderContext, lifetime: DriverLifetime) {

        private val device = context.device
        private val aligned = maxOf(2L * Int.SIZE_BYTES, VkApplication.physicalDevice.limits.minStorageBufferOffsetAlignment())
        private val bytes = Math.toIntExact(aligned + 2 * Int.SIZE_BYTES)
        private val input = lifetime.acquire {
            device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.STORAGE), MemoryUsage.DYNAMIC))
        }
        private val narrow = StorageBuffer(BufferRange(input, 0, Int.SIZE_BYTES.toLong()))
        private val wide = StorageBuffer(BufferRange(input, 0, 2L * Int.SIZE_BYTES))
        private val other = StorageBuffer(BufferRange(input, aligned, Int.SIZE_BYTES.toLong()))
        private val pixel = lifetime.acquire {
            device.createBuffer(BufferDescription(Int.SIZE_BYTES.toLong(), setOf(BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE)))
        }
        private val output = StorageBuffer(BufferRange(pixel))
        private val read = lifetime.acquire {
            device.createBuffer(BufferDescription(RESULT_BYTES.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        }
        private val gradient = lifetime.acquire { context.createRgbaTexture(2, 1, byteArrayOf(-1, 0, 0, -1, 0, 0, -1, -1)) }
        private val blue = lifetime.acquire { context.createRgbaTexture(1, 1, byteArrayOf(0, 0, -1, -1)) }
        private val nearest = lifetime.acquire { context.createSampler(TextureSampling.NEAREST) }
        private val linear = lifetime.acquire { context.createSampler(TextureSampling.LINEAR) }
        private val nearestGradient = SampledImage(gradient, nearest)
        private val bindings = listOf(
            ComputeBinding(StorageAccess.READ, sampled = true),
            ComputeBinding(StorageAccess.READ),
            ComputeBinding(StorageAccess.WRITE)
        )
        private val pipeline = lifetime.acquire { device.createComputePipeline(KERNEL, bindings, 1) }
        private val expected = ByteArray(RESULT_BYTES)
        private var offset = 0

        fun record(frame: Int) {
            val base = 40 * frame
            replace(base + 1, base + 2)
            group(nearestGradient, narrow, false, base + 1, 1)
            group(SampledImage(blue, nearest), narrow, true, base + 1, 1)
            group(nearestGradient, narrow, false, base + 1, 1) // Return to the first set after a texture switch.
            group(SampledImage(gradient, linear), narrow, true, base + 1, 1)
            group(nearestGradient, wide, false, base + 1, 2)
            group(nearestGradient, other, false, base + 2, 1)
            replace(base + 3, base + 4) // Full update while busy: the same public range now resolves to a different allocation.
            group(nearestGradient, other, false, base + 4, 1)
            group(nearestGradient, narrow, false, base + 3, 1)
            if (frame == FRAMES - 1) {
                nearest.cleanup()
                assertThrows(IllegalStateException::class.java) {
                    pipeline.dispatch(listOf(nearestGradient, narrow, output), 1, constants = intArrayOf(0))
                }
            }
        }

        private fun group(image: SampledImage, range: StorageBuffer, filtered: Boolean, word: Int, length: Int) {
            val resources = listOf(image, range, output)
            repeat(REPEATS) { iteration ->
                pipeline.dispatch(resources, 1, constants = intArrayOf(iteration))
            }
            pixel.copyTo(read, Int.SIZE_BYTES.toLong(), destinationOffset = offset.toLong())
            expected[offset++] = if (filtered) -1 else 0
            expected[offset++] = word.toByte()
            expected[offset++] = (length + REPEATS - 1).toByte()
            expected[offset++] = -1
        }

        private fun replace(first: Int, second: Int) {
            val data = BufferFactory.Default.allocate(bytes, ByteOrder.LITTLE_ENDIAN)
            try {
                repeat(bytes / Int.SIZE_BYTES) { index ->
                    data.writeInt(when (index.toLong() * Int.SIZE_BYTES) {
                        0L -> first
                        aligned -> second
                        else -> 0
                    })
                }
                data.position(0)
                input.write(data)
            } finally {
                data.freeNativeMemory()
            }
        }

        fun verify() {
            assertArrayEquals(expected, read.read())
        }
    }
}
