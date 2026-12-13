package arc.samples

import arc.graphics.DeviceResource
import arc.graphics.RenderContext
import arc.shader.ShaderInstance
import arc.texture.Texture
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class DeviceResourceTest {

    @Test
    fun keepsOnlyCompatibleResources() {
        val context = Context()
        var closed = 0
        val resource = DeviceResource { _, scope -> scope.own(AutoCloseable { closed++ }) }
        val first = resource.get(context)
        context.surfaceGeneration++
        assertSame(first, resource.get(context))
        assertEquals(0, closed)

        context.resourceGeneration++
        val next = resource.get(context)
        assertNotSame(first, next)
        assertEquals(1, closed)

        // Different contexts can have the same numeric generation.
        assertNotSame(next, resource.get(Context(context.resourceGeneration)))
        assertEquals(2, closed)
        resource.close()
        resource.close()
        assertEquals(3, closed)
        assertFailsWith<IllegalStateException> { resource.get(context) }
    }

    @Test
    fun rollsBackFailedBuild() {
        val context = Context()
        val released = mutableListOf<Int>()
        var attempt = 0
        val resource = DeviceResource { _, scope ->
            scope.own(AutoCloseable { released += 1 })
            scope.own(AutoCloseable { released += 2 })
            attempt++
            if (attempt == 1) error("Upload failed")
            attempt
        }

        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(listOf(2, 1), released)
        assertEquals(2, resource.get(context))
        resource.close()
        assertEquals(listOf(2, 1, 2, 1), released)
    }

    @Test
    fun retriesAfterRecursiveBuild() {
        val context = Context()
        var closed = 0
        var recursive = true
        lateinit var resource: DeviceResource<Unit>
        resource = DeviceResource { current, scope ->
            scope.own(AutoCloseable { closed++ })
            if (recursive) {
                recursive = false
                resource.get(current)
            }
        }

        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(1, closed)
        resource.get(context)
        resource.close()
        assertEquals(2, closed)
    }

    @Test
    fun rejectsCloseDuringBuild() {
        val context = Context()
        var closed = 0
        lateinit var resource: DeviceResource<Unit>
        resource = DeviceResource { _, scope ->
            scope.own(AutoCloseable { closed++ })
            resource.close()
        }
        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(1, closed)
    }

    private class Context(override var resourceGeneration: Long = 1L) : RenderContext {

        override var surfaceGeneration = 1L
        override val shader get() = error("Unexpected shader access")
        override val texture get() = error("Unexpected texture access")
        override val drawer get() = error("Unexpected drawer access")

        override fun bindShader(shader: ShaderInstance) = Unit
        override fun bindTexture(texture: Texture) = Unit
        override fun beginFrame() = Unit
        override fun endFrame() = Unit
        override fun enableDepthTest() = Unit
        override fun disableDepthTest() = Unit
        override fun enableCull() = Unit
        override fun disableCull() = Unit
        override fun enableBlend() = Unit
        override fun disableBlend() = Unit
        override fun colorMask(red: Boolean, green: Boolean, blue: Boolean, alpha: Boolean) = Unit
        override fun depthMask(value: Boolean) = Unit
        override fun setViewport(x: Int, y: Int, width: Int, height: Int) = Unit
        override fun resetViewport() = Unit
        override fun clearColor(red: Float, green: Float, blue: Float, alpha: Float) = Unit
        override fun clear(color: Boolean, depth: Boolean, stencil: Boolean) = Unit
    }
}
