package arc.window.egl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assumptions.assumeFalse
import org.junit.jupiter.api.Test
import org.lwjgl.egl.EGL10
import org.lwjgl.egl.EGL12
import org.lwjgl.egl.EGL14
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES20
import org.lwjgl.system.MemoryStack
import java.nio.IntBuffer
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit

class EglContextTest {

    @Test
    fun keepsOtherContextAndItsPixelsAlive() {
        val display = requirePbufferDisplay()
        EglContext().use { first ->
            EglContext().use { second ->
                first.createOffscreen(8, 8)
                val red = EglBinding.current()
                val firstCapabilities = GLES.createCapabilities()
                clear(1f, 0f)
                try {
                    second.createOffscreen(16, 8)
                    val green = EglBinding.current()
                    assertEquals(red.display, green.display)
                    assertNotEquals(red.context, green.context)
                    val secondCapabilities = GLES.createCapabilities()
                    clear(0f, 1f)

                    first.makeCurrent()
                    GLES.setCapabilities(firstCapabilities)
                    assertPixel(red = true)
                    second.makeCurrent()
                    GLES.setCapabilities(secondCapabilities)
                    first.close()
                    first.close()
                    assertEquals(green, EglBinding.current())
                    assertNotNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
                    assertPixel(red = false)
                    val width = IntArray(1)
                    checkEgl(EGL10.eglQuerySurface(display, green.draw, EGL10.EGL_WIDTH, width), "eglQuerySurface")
                    assertEquals(16, width[0])
                } finally {
                    GLES.setCapabilities(null)
                }
            }
        }
        assertReleased(display)
    }

    @Test
    fun releasesOneRenderThreadWithoutInvalidatingAnother() {
        val display = requirePbufferDisplay()
        EglContext().use { first ->
            first.createOffscreen(8, 8)
            val before = EglBinding.current()
            val other = FutureTask {
                EglContext().use { second ->
                    second.createOffscreen(8, 8)
                    val current = EglBinding.current()
                    assertEquals(display, current.display)
                    assertNotEquals(before.context, current.context)
                }
            }
            Thread(other).start()
            other.get(10, TimeUnit.SECONDS)
            assertEquals(before, EglBinding.current())
            assertNotNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
        }
        assertReleased(display)
    }

    @Test
    fun restoresSeparateDrawReadSurfacesAndAnEmptyBinding() {
        val display = requirePbufferDisplay()
        EglContext().use { first ->
            EglContext().use { second ->
                first.createOffscreen(8, 8)
                val a = EglBinding.current()
                second.createOffscreen(8, 8)
                val b = EglBinding.current()
                val split = b.copy(read = a.read)
                split.bind()
                assertThrows(IllegalStateException::class.java) {
                    a.whileCurrent {
                        assertEquals(a, EglBinding.current())
                        error("Rejected interval change")
                    }
                }
                assertEquals(split, EglBinding.current())

                b.detachIfCurrent()
                a.whileCurrent { assertEquals(a, EglBinding.current()) }
                assertEquals(EGL10.EGL_NO_CONTEXT, EGL14.eglGetCurrentContext())
            }
        }
        assertReleased(display)
    }

    @Test
    fun leavesAnExternallyInitializedDisplayAndApiAlone() {
        val display = requirePbufferDisplay()
        checkEgl(EGL10.eglInitialize(display, null as IntBuffer?, null), "eglInitialize(host)")
        val previous = EGL12.eglQueryAPI()
        try {
            // Some EGL implementations only support ES. A desktop GL API selection must also be preserved.
            if (EGL10.eglQueryString(display, EGL12.EGL_CLIENT_APIS).orEmpty().split(' ').contains("OpenGL")) {
                checkEgl(EGL12.eglBindAPI(EGL14.EGL_OPENGL_API), "eglBindAPI(host)")
            }
            val selected = EGL12.eglQueryAPI()
            EglContext().use { context ->
                context.createOffscreen(8, 8)
                assertEquals(selected, EGL12.eglQueryAPI())
                assertNotNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
            }
            assertEquals(selected, EGL12.eglQueryAPI())
            assertNotNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
        } finally {
            checkEgl(EGL12.eglBindAPI(previous), "eglBindAPI(host restore)")
            checkEgl(EGL10.eglTerminate(display), "eglTerminate(host)")
        }
    }

    @Test
    fun rollsBackUnsatisfiedWindowConfigWithoutReleasingAPeer() {
        val display = requirePbufferDisplay()
        EglContext().use { peer ->
            peer.createOffscreen(8, 8)
            assumeFalse(supportsSurface(display, EGL10.EGL_WINDOW_BIT)) { "Fixture needs a pbuffer-only EGL display" }
            val current = EglBinding.current()
            EglContext().use { failed ->
                // No matching window configs: creation fails before a native window handle can be used.
                assertThrows(IllegalStateException::class.java) { failed.create(1L) }
                assertThrows(IllegalStateException::class.java) { failed.createOffscreen(8, 8) }
            }
            assertEquals(current, EglBinding.current())
            assertNotNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
            val height = IntArray(1)
            checkEgl(EGL10.eglQuerySurface(display, current.draw, EGL10.EGL_HEIGHT, height), "eglQuerySurface")
            assertEquals(8, height[0])
        }
        assertReleased(display)
    }

    @Test
    fun enforcesSingleUseOwnerAndFixedOffscreenSize() {
        val display = requirePbufferDisplay()
        EglContext().use { context ->
            assertThrows(IllegalArgumentException::class.java) { context.createOffscreen(0, 8) }
            context.createOffscreen(8, 8)
            val current = EglBinding.current()
            context.resize(8, 8)
            context.swapBuffers()
            context.isVsync = false
            assertFalse(context.isVsync)
            assertThrows(IllegalStateException::class.java) { context.resize(16, 8) }
            assertThrows(IllegalStateException::class.java) { context.createOffscreen(8, 8) }
            val other = FutureTask { runCatching(context::close).exceptionOrNull() }
            Thread(other).start()
            assertInstanceOf(IllegalStateException::class.java, other.get(3, TimeUnit.SECONDS))
            assertEquals(current, EglBinding.current())
            context.close()
            assertThrows(IllegalStateException::class.java, context::makeCurrent)
        }
        assertReleased(display)
    }

    private fun clear(red: Float, green: Float) {
        GLES20.glClearColor(red, green, 0f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT)
    }

    private fun assertPixel(red: Boolean) {
        MemoryStack.stackPush().use { stack ->
            val rgba = stack.malloc(4)
            GLES20.glReadPixels(0, 0, 1, 1, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba)
            assertEquals(GLES20.GL_NO_ERROR, GLES20.glGetError())
            assertEquals(if (red) -1 else 0, rgba[0].toInt())
            assertEquals(if (red) 0 else -1, rgba[1].toInt())
        }
    }
}
