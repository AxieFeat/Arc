package arc.graphics

import arc.texture.Texture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class RenderTextureTest {

    @Test
    fun cleanupClosesEveryAllocatedViewOnceEvenAfterFailure() {
        val device = Device()
        val texture = RenderTexture(device, TextureDescription(Attachment(4, 4), layers = 3))
        val first = texture[Subresource(layer = 0)]
        assertSame(first, texture[Subresource(layer = 0)])
        texture[Subresource(layer = 1)]
        texture[Subresource(layer = 2)]

        val failure = assertFailsWith<IllegalStateException> { texture.close() }
        assertEquals("view 2", failure.message)
        assertEquals("view 1", failure.suppressedExceptions.single().message)
        assertEquals(listOf(2, 1, 0), device.released)

        texture.close()
        assertEquals(listOf(2, 1, 0), device.released)
        assertFailsWith<IllegalStateException> { texture[Subresource()] }
    }

    @Test
    fun invalidViewDoesNotReleaseExistingAllocations() {
        val device = Device()
        RenderTexture(device, TextureDescription(Attachment(4, 4), layers = 2)).use { texture ->
            val first = texture[Subresource()]
            assertFailsWith<IllegalArgumentException> { texture[Subresource(layer = 2)] }
            assertSame(first, texture[Subresource()])
            assertEquals(emptyList(), device.released)
        }
        assertEquals(listOf(0), device.released)
    }

    private class Device : GraphicsDevice {

        val released = mutableListOf<Int>()
        private var next = 0

        override val resourceGeneration = 1L
        override val capabilities = RenderCapabilities()
        override val statistics = GraphicsStatistics()

        override fun createBuffer(description: BufferDescription): GraphicsBuffer = error("Unexpected buffer")
        override fun createRgbaTexture(width: Int, height: Int, rgba: ByteArray): Texture = error("Unexpected texture")
        override fun createSampler(sampling: TextureSampling): TextureSampler = error("Unexpected sampler")

        override fun createRenderTarget(width: Int, height: Int, depthStencil: Boolean): RenderTarget {
            val index = next++
            return object : RenderTarget {
                override val width = width
                override val height = height
                override val depthStencil = depthStencil
                override val resourceGeneration = this@Device.resourceGeneration
                override val colorTexture: Texture get() = error("Unexpected texture")

                override fun resize(width: Int, height: Int): Boolean = error("Unexpected resize")

                override fun cleanup() {
                    released.add(index)
                    check(index == 0) { "view $index" }
                }
            }
        }
    }
}
