package arc.gltest

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.DrawerMode
import arc.graphics.MemoryUsage
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import com.ditchoom.buffer.DirectJvmBuffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestReporter
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.egl.EGL10
import java.nio.ByteBuffer
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class LiveRenderContextTest {

    @Test
    fun returnsToExistingBuffer() = withPassContext {
        EglSibling().use { pair ->
            val first = NativeContext.device
            val generation = NativeContext.resourceGeneration
            val payload = byteArrayOf(1, 2, 3, 4)
            val bytes = DirectJvmBuffer(ByteBuffer.allocateDirect(payload.size).put(payload).flip())
            val description = BufferDescription(payload.size.toLong(), setOf(BufferUsage.TRANSFER_SOURCE))
            first.createBuffer(description).use { source ->
                source.write(bytes)
                try {
                    pair.selectSecond()
                    assertNotSame(first, NativeContext.device)
                    assertNotEquals(generation, NativeContext.resourceGeneration)
                    assertThrows(IllegalStateException::class.java) { source.write(bytes) }
                    assertThrows(IllegalStateException::class.java) { first.createBuffer(description).close() }
                } finally {
                    pair.selectFirst()
                }
                assertSame(first, NativeContext.device)
                assertEquals(generation, NativeContext.resourceGeneration)
                val readback = BufferDescription(payload.size.toLong(), setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK)
                NativeContext.device.createBuffer(readback).use { destination ->
                    source.copyTo(destination, payload.size.toLong())
                    assertArrayEquals(payload, destination.read(0, payload.size))
                }
            }
        }
    }

    @Test
    fun isolatesBindingsAndPassStacks() = withPassContext {
        EglSibling().use { pair ->
            VertexArrayScene().use { left ->
                NativeContext.device.createRgbaTexture(1, 1, byteArrayOf(-1, 0, 0, -1)).use { texture ->
                    NativeContext.bindTexture(texture)
                    val shader = NativeContext.shader
                    val program = NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM)
                    val bound = NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_2D)
                    val outer = NativeContext.beginScopedPass(emptySet())
                    NativeGl.glViewport(1, 2, 3, 4)
                    try {
                        pair.selectSecond()
                        VertexArrayScene().use { right ->
                            val other = NativeContext.beginScopedPass(emptySet())
                            try {
                                right.submit(0)
                                right.assertPixel(MAX_CHANNEL, 0)
                                pair.selectFirst()
                                assertSame(shader, NativeContext.shader)
                                assertSame(texture, NativeContext.texture)
                                assertEquals(program, NativeGl.glGetInteger(NativeGl.GL_CURRENT_PROGRAM))
                                assertEquals(bound, NativeGl.glGetInteger(NativeGl.GL_TEXTURE_BINDING_2D))
                                NativeContext.beginScopedPass(emptySet()).use {
                                    assertThrows(IllegalStateException::class.java) { outer.close() }
                                    assertThrows(IllegalStateException::class.java) { NativeContext.releaseCurrent() }
                                }
                                outer.close()
                                left.submit(1)
                                left.assertPixel(0, MAX_CHANNEL)
                            } finally {
                                pair.selectSecond()
                                other.close()
                            }
                        }
                    } finally {
                        pair.selectFirst()
                        outer.close()
                    }
                }
            }
        }
    }

    @Test
    fun retiresOnlySelectedContext(report: TestReporter) = withPassContext {
        EglSibling().use { pair ->
            VertexArrayScene().use { first ->
                val original = submittedNames(first)
                val oldSlot = checkNotNull(NativeIdentity.state())
                try {
                    pair.selectSecond()
                    VertexArrayScene().use { second ->
                        val retiring = submittedNames(second)
                        report.publishEntry("Native (VAO, VBO) names", "first=$original, second=$retiring")
                        val owner = NativeContext.device
                        val generation = NativeContext.resourceGeneration
                        NativeContext.releaseCurrent(oldSlot)
                        assertTrue(NativeGl.glIsVertexArray(retiring.first))
                        assertSame(owner, HostedGraphics.currentRenderContext().device)
                        // Shader is caller-owned; the device owns the buffers and cached VAO under test.
                        NativeContext.shader.cleanup()
                        HostedGraphics.releaseCurrentRenderContext()
                        HostedGraphics.releaseCurrentRenderContext()
                        assertFalse(NativeGl.glIsVertexArray(retiring.first))
                        assertFalse(NativeGl.glIsBuffer(retiring.second))
                        assertNotSame(owner, NativeContext.device)
                        assertNotEquals(generation, NativeContext.resourceGeneration)
                    }
                } finally {
                    pair.selectFirst()
                }
                assertTrue(NativeGl.glIsVertexArray(original.first))
                assertTrue(NativeGl.glIsBuffer(original.second))
                first.submit(1)
                first.assertPixel(0, MAX_CHANNEL)
            }
        }
    }

    @Test
    fun releasesLegacyScratchArray() = withPassContext {
        val layout = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val bytes = DirectJvmBuffer(ByteBuffer.allocateDirect(3 * layout.nextOffset))
        val old = NativeContext.resourceGeneration
        VertexArrayScene().use {
            LegacyBuffer(DrawerMode.TRIANGLES, layout, bytes, 3).use { buffer ->
                NativeContext.drawer.draw(buffer)
            }
            val scope = checkNotNull(NativeIdentity.state())
            val scratch = scope.vertexArray { error("Drawing should already have allocated its VAO") }
            assertTrue(NativeGl.glIsVertexArray(scratch))
            NativeContext.shader.cleanup()
            NativeContext.releaseCurrent()
            assertFalse(NativeGl.glIsVertexArray(scratch))
            assertNotEquals(old, NativeContext.resourceGeneration)
        }
    }

    @Test
    fun rejectsWrongContextRestore() = withPassContext {
        EglSibling().use { pair ->
            val scope = NativeContext.beginScopedPass(emptySet())
            try {
                pair.selectSecond()
                NativeGl.glViewport(2, 1, 4, 3)
                assertThrows(IllegalStateException::class.java) { scope.close() }
                val box = IntArray(4)
                NativeGl.glGetIntegerv(NativeGl.GL_VIEWPORT, box)
                assertArrayEquals(intArrayOf(2, 1, 4, 3), box)
            } finally {
                pair.selectFirst()
                scope.close()
            }
        }
    }

    @Test
    fun overlapsIndependentThreads() = withPassContext {
        val display = EGL10.eglGetCurrentDisplay()
        val leftDevice = NativeContext.device
        val leftPass = NativeContext.beginScopedPass(emptySet())
        val ready = CountDownLatch(1)
        val closed = CountDownLatch(1)
        var problem: Throwable? = null
        val second = thread {
            try {
                createPbuffer(display) {
                    try {
                        NativeContext.beginScopedPass(emptySet()).use {
                            assertNotSame(leftDevice, NativeContext.device)
                            ready.countDown()
                            assertTrue(closed.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
                        }
                    } finally {
                        NativeContext.releaseCurrent()
                    }
                }
            } catch (failure: Throwable) {
                problem = failure
                ready.countDown()
            }
        }
        try {
            assertTrue(ready.await(TIMEOUT_SECONDS, TimeUnit.SECONDS))
            assertSame(leftDevice, NativeContext.device)
            leftPass.close()
        } finally {
            closed.countDown()
            second.join(TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS))
            leftPass.close()
        }
        assertFalse(second.isAlive)
        problem?.let { throw it }
    }

    @Test
    fun rejectsBorrowedCapabilities() = withPassContext {
        val device = NativeContext.device
        val install = savedCapabilities()
        var access: Throwable? = null
        var release: Throwable? = null
        thread {
            // Installing the same table on another thread must not authorize any native calls.
            install()
            try {
                access = runCatching { HostedGraphics.currentRenderContext() }.exceptionOrNull()
                release = runCatching { HostedGraphics.releaseCurrentRenderContext() }.exceptionOrNull()
            } finally {
                clearCapabilities()
            }
        }.join()
        assertTrue(access is IllegalStateException)
        assertTrue(release is IllegalStateException)
        assertSame(device, NativeContext.device)
        assertEquals(NativeGl.GL_NO_ERROR, NativeGl.glGetError())
    }

    private fun submittedNames(scene: VertexArrayScene): Pair<Int, Int> {
        scene.submit(0)
        scene.assertPixel(MAX_CHANNEL, 0)
        val buffer = IntArray(4)
        NativeGl.glGetVertexAttribiv(0, NativeGl.GL_VERTEX_ATTRIB_ARRAY_BUFFER_BINDING, buffer)
        return NativeGl.glGetInteger(NativeGl.GL_VERTEX_ARRAY_BINDING) to buffer[0]
    }

    private companion object {

        const val MAX_CHANNEL = 255
        const val TIMEOUT_SECONDS = 10L
    }
}
