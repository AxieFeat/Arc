package arc.graphics

import arc.texture.Texture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class RenderTextureTest {

    @Test
    fun closesAllViewsOnceOnFailure() {
        val device = Device(failOnRelease = true)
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
    fun invalidViewKeepsAllocations() {
        val device = Device()
        RenderTexture(device, TextureDescription(Attachment(4, 4), layers = 2)).use { texture ->
            val first = texture[Subresource()]
            assertFailsWith<IllegalArgumentException> { texture[Subresource(layer = 2)] }
            assertSame(first, texture[Subresource()])
            assertEquals(emptyList(), device.released)
        }
        assertEquals(listOf(0), device.released)
    }

    @Test
    fun namedFacesShareNumericViews() {
        val faces = listOf(
            CubeMapFace.POSITIVE_X, CubeMapFace.NEGATIVE_X,
            CubeMapFace.POSITIVE_Y, CubeMapFace.NEGATIVE_Y,
            CubeMapFace.POSITIVE_Z, CubeMapFace.NEGATIVE_Z
        )
        val description = TextureDescription(Attachment(8, 8), levels = 4, layers = 2, cube = true)
        val device = Device()
        RenderTexture(device, description).use { texture ->
            for ((index, face) in faces.withIndex()) {
                val target = texture.cubeFace(face, mip = 2, layer = 1)
                assertEquals(2, target.width)
                assertEquals(2, target.height)
                assertSame(target, texture[Subresource(mip = 2, layer = 1, face = index)])
            }
        }
        assertEquals(faces.indices.reversed().toList(), device.released)
    }

    @Test
    fun layerAndMipSelectDistinctViews() {
        val device = Device()
        val description = TextureDescription(Attachment(4, 4), levels = 2, layers = 2, cube = true)
        RenderTexture(device, description).use { texture ->
            val face = CubeMapFace.NEGATIVE_Z
            val base = texture.cubeFace(face)
            assertNotSame(base, texture.cubeFace(face, layer = 1))
            assertNotSame(base, texture.cubeFace(face, mip = 1))
            assertSame(base, texture[Subresource(face)])
        }
        assertEquals(listOf(2, 1, 0), device.released)
    }

    @Test
    fun rejectsInvalidFaceRequests() {
        val device = Device()
        val face = CubeMapFace.POSITIVE_X
        RenderTexture(device, TextureDescription(Attachment(4, 2))).use { texture ->
            assertFailsWith<IllegalArgumentException> { texture.cubeFace(face) }
        }
        val cube = RenderTexture(device, TextureDescription(Attachment(4, 4), cube = true))
        cube.use {
            for (index in listOf(-1, 1)) {
                assertFailsWith<IllegalArgumentException> { cube.cubeFace(face, mip = index) }
                assertFailsWith<IllegalArgumentException> { cube.cubeFace(face, layer = index) }
            }
        }
        assertFailsWith<IllegalStateException> { cube.cubeFace(face) }
        assertEquals(emptyList(), device.released)
    }

    private class Device(private val failOnRelease: Boolean = false) : GraphicsDevice {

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
                    check(!failOnRelease || index == 0) { "view $index" }
                }
            }
        }
    }
}
