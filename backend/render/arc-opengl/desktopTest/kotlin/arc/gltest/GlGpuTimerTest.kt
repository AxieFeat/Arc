package arc.gltest

import arc.ArcObjectProvider
import arc.graphics.GpuTimer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL33C as GL
import org.lwjgl.opengl.GL44C
import java.nio.ByteBuffer
import java.util.concurrent.CompletableFuture

@EnabledIfEnvironmentVariable(named = "ARC_TEST_EGL", matches = "true")
class GlGpuTimerTest {

    @Test
    fun reportsTimestampSupport() = withPbuffer {
        installFactories()
        val device = NativeContext.device
        try {
            val supported = getCapabilities().let { it.OpenGL33 || it.GL_ARB_timer_query }
            val bits = if (supported) GL.glGetQueryi(GL.GL_TIMESTAMP, GL.GL_QUERY_COUNTER_BITS) else 0
            assertEquals(bits in 1..Long.SIZE_BITS, device.capabilities.timestamps)
            if (!device.capabilities.timestamps) {
                assertThrows(UnsupportedOperationException::class.java) { device.createGpuTimer(1) }
            }
            assertEquals(GL.GL_NO_ERROR, GL.glGetError())
        } finally {
            NativeContext.releaseDevice()
        }
    }

    @Test
    fun recordsOverlappingRegions() = withPbuffer {
        installFactories()
        val device = NativeContext.device
        assumeTrue(device.capabilities.timestamps) { "No timestamp counter bits" }
        val hostQuery = GL.glGenQueries()
        try {
            GL.glBeginQuery(GL.GL_TIME_ELAPSED, hostQuery)
            try {
                device.createGpuTimer(2).use { outer ->
                    device.createGpuTimer(1).use { inner ->
                        assertNull(outer.poll())
                        assertTrue(outer.begin())
                        assertTrue(inner.begin())
                        GL.glClear(GL.GL_COLOR_BUFFER_BIT)
                        inner.end()
                        outer.end()
                        assertTrue(outer.begin())
                        outer.end()
                        assertFalse(outer.begin())
                        assertFalse(inner.begin())
                        assertEquals(hostQuery, GL.glGetQueryi(GL.GL_TIME_ELAPSED, GL.GL_CURRENT_QUERY))
                        GL.glFinish()
                        val outside = checkNotNull(outer.poll())
                        val inside = checkNotNull(inner.poll())
                        assertTrue(outside >= inside && inside >= 0L)
                        assertNotNull(outer.poll())
                        assertNull(outer.poll())
                        assertTrue(inner.begin())
                        inner.end()
                    }
                }
            } finally {
                GL.glEndQuery(GL.GL_TIME_ELAPSED)
            }
            assertEquals(GL.GL_NO_ERROR, GL.glGetError())
        } finally {
            GL.glDeleteQueries(hostQuery)
            NativeContext.releaseDevice()
        }
    }

    @Test
    fun restoresHostQueryBuffer() = withPbuffer {
        installFactories()
        val device = NativeContext.device
        assumeTrue(device.capabilities.timestamps)
        assumeTrue(getCapabilities().let { it.OpenGL44 || it.GL_ARB_query_buffer_object })
        val host = GL.glGenBuffers()
        val sentinel = byteArrayOf(1, 2, 3, 4)
        val target = GL44C.GL_QUERY_BUFFER
        try {
            GL.glBindBuffer(target, host)
            GL.glBufferData(target, ByteBuffer.allocateDirect(sentinel.size).put(sentinel).flip(), GL.GL_STREAM_DRAW)
            device.createGpuTimer(1).use { timer ->
                assertNull(timer.poll())
                timedClear(timer)
                GL.glFinish()
                assertNotNull(timer.poll())
            }
            assertEquals(host, GL.glGetInteger(GL44C.GL_QUERY_BUFFER_BINDING))
            val actual = ByteBuffer.allocateDirect(sentinel.size)
            GL.glGetBufferSubData(target, 0L, actual)
            assertArrayEquals(sentinel, ByteArray(actual.remaining()).also { actual.get(it) })
            assertEquals(GL.GL_NO_ERROR, GL.glGetError())
        } finally {
            GL.glDeleteBuffers(host)
            NativeContext.releaseDevice()
        }
    }

    @Test
    fun releaseClosesOutstandingTimer() = withPbuffer {
        installFactories()
        val device = NativeContext.device
        assumeTrue(device.capabilities.timestamps)
        assertThrows(IllegalArgumentException::class.java) { device.createGpuTimer(0) }
        val timer = device.createGpuTimer(1)
        CompletableFuture.runAsync {
            assertThrows(IllegalStateException::class.java) { timer.begin() }
            assertThrows(IllegalStateException::class.java) { timer.cleanup() }
        }.join()
        timedClear(timer)
        NativeContext.releaseDevice()
        assertThrows(IllegalStateException::class.java) { timer.begin() }
        assertThrows(IllegalStateException::class.java) { timer.poll() }
        timer.cleanup()
        assertEquals(GL.GL_NO_ERROR, GL.glGetError())
    }

    private fun timedClear(timer: GpuTimer) {
        assertTrue(timer.begin())
        GL.glClear(GL.GL_COLOR_BUFFER_BIT)
        timer.end()
    }

    private fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }
}
