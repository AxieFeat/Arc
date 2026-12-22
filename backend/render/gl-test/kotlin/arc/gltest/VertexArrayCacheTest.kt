package arc.gltest

import arc.graphics.BufferRange
import arc.graphics.GeometryDraw
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexLayout
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class VertexArrayCacheTest {

    @Test
    fun restoresArrayForCachedDraws() = withPbuffer {
        VertexArrayScene().use { scene ->
            val host = NativeGl.glGenVertexArrays()
            val stats = scene.device.statistics
            stats.enabled = true
            try {
                scene.submit(0)
                val red = currentArray()
                scene.assertPixel(red = 255, green = 0)
                scene.submit(1)
                val green = currentArray()
                assertEquals(hasBaseInstance, red == green)
                scene.assertPixel(red = 0, green = 255)
                scene.submit(0, withIndex = true)
                val indexed = currentArray()
                assertNotEquals(red, indexed)
                assertNotEquals(0, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
                scene.assertPixel(red = 255, green = 0)
                NativeGl.glBindVertexArray(host)
                scene.submit(1)
                assertEquals(green, currentArray())
                scene.assertPixel(red = 0, green = 255)
                scene.submit(0)
                assertEquals(red, currentArray())
                assertEquals(0, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
                scene.assertPixel(red = 255, green = 0)
                assertEquals(if (hasBaseInstance) 2L else 3L, stats.geometryCacheMisses)
                scene.releaseIndices()
                assertFalse(NativeGl.glIsVertexArray(indexed))
                assertTrue(NativeGl.glIsVertexArray(green))
                assertTrue(NativeGl.glIsVertexArray(host))
                assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
            } finally {
                NativeGl.glDeleteVertexArrays(host)
            }
        }
    }

    @Test
    fun distinguishesAttributeLayouts() = withPbuffer {
        VertexArrayScene().use { scene ->
            val ordinary = scene.command(0)
            val vertices = ordinary.mesh.vertices
            val layout = VertexLayout(listOf(VertexBinding(vertices.single().format, locations = mapOf(0 to 2))))
            val changed = GeometryDraw(Mesh(vertices, layout = layout), ordinary.section, ordinary.instances, 1, 0)
            changed.validate(scene.device)
            scene.device.draw(ordinary)
            val original = currentArray()
            scene.device.draw(changed)
            assertNotEquals(original, currentArray())
            val enabled = IntArray(4)
            NativeGl.glGetVertexAttribiv(0, NativeGl.GL_VERTEX_ATTRIB_ARRAY_ENABLED, enabled)
            assertEquals(0, enabled[0])
            NativeGl.glGetVertexAttribiv(2, NativeGl.GL_VERTEX_ATTRIB_ARRAY_ENABLED, enabled)
            assertEquals(1, enabled[0])
            scene.device.draw(ordinary)
            assertEquals(original, currentArray())
            scene.assertPixel(red = 255, green = 0)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    @Test
    fun toleratesReentrantBufferReads() = withPbuffer {
        VertexArrayScene().use { scene ->
            val ordinary = scene.command(0)
            val nested = scene.command(1, withIndex = true)
            val storage = checkNotNull(ordinary.instances)
            var onRead: (() -> Unit)? = null
            val instance = object : InstanceBuffer by storage {
                override val range: BufferRange
                    get() {
                        val action = onRead
                        onRead = null
                        action?.invoke()
                        return storage.range
                    }
            }
            val outer = GeometryDraw(ordinary.mesh, ordinary.section, instance, 1, 0)
            outer.validate(scene.device)
            var nestedArray = 0
            onRead = {
                scene.device.draw(nested)
                nestedArray = currentArray()
            }
            scene.device.draw(outer)
            assertNotEquals(0, nestedArray)
            assertNotEquals(nestedArray, currentArray())
            assertEquals(0, NativeGl.glGetInteger(NativeGl.GL_ELEMENT_ARRAY_BUFFER_BINDING))
            scene.assertPixel(red = 255, green = 0)
            scene.device.draw(nested)
            assertEquals(nestedArray, currentArray())
            scene.assertPixel(red = 0, green = 255)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    @Test
    fun evictsByBindingContents() = withPbuffer {
        val capacity = 256
        VertexArrayScene(capacity + 1).use { scene ->
            val stats = scene.device.statistics
            stats.enabled = true
            for (record in 0..capacity) scene.submitRange(record)
            assertEquals(capacity + 1L, stats.geometryCacheMisses)
            scene.submitRange(capacity)
            scene.assertPixel(red = 255, green = 0)
            assertEquals(capacity + 1L, stats.geometryCacheMisses)
            scene.submitRange(0)
            scene.assertPixel(red = 255, green = 0)
            assertEquals(capacity + 2L, stats.geometryCacheMisses)
            assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
        }
    }

    private fun currentArray() = NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING)
}
