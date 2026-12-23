package arc.window.egl

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assumptions.abort
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.lwjgl.egl.EGL10
import org.lwjgl.egl.EGL12
import org.lwjgl.egl.EGL14
import org.lwjgl.egl.EGL15
import org.lwjgl.system.MemoryStack
import java.nio.IntBuffer

/** Probe raw EGL independently of the resource manager; skip when the host cannot supply this fixture. */
internal fun requirePbufferDisplay(): Long {
    val display = try {
        EGL10.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
    } catch (failure: LinkageError) {
        abort("EGL loader unavailable: ${failure.message}")
    }
    assumeTrue(display != EGL10.EGL_NO_DISPLAY) { "No EGL display; try EGL_PLATFORM=surfaceless on Linux" }
    assumeTrue(EGL10.eglQueryString(display, EGL10.EGL_VERSION) == null) { "Fixture requires an unused default EGL display" }
    EGL10.eglGetError()
    assumeTrue(EGL10.eglInitialize(display, null as IntBuffer?, null)) { "No usable EGL display; try EGL_PLATFORM=surfaceless on Linux" }
    try {
        assumeTrue(supportsSurface(display, EGL10.EGL_PBUFFER_BIT)) { "No RGBA8/D24S8 GLES 3 pbuffer configuration" }
    } finally {
        checkEgl(EGL10.eglTerminate(display), "eglTerminate(probe)")
    }
    return display
}

@Suppress("MagicNumber") // The fixture requests the engine's RGBA8/D24S8 pixel format.
internal fun supportsSurface(display: Long, type: Int): Boolean = MemoryStack.stackPush().use { stack ->
    val attributes = stack.ints(
        EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8, EGL10.EGL_ALPHA_SIZE, 8,
        EGL10.EGL_DEPTH_SIZE, 24, EGL10.EGL_STENCIL_SIZE, 8,
        EGL12.EGL_RENDERABLE_TYPE, EGL15.EGL_OPENGL_ES3_BIT, EGL10.EGL_SURFACE_TYPE, type, EGL10.EGL_NONE
    )
    val count = stack.mallocInt(1)
    checkEgl(EGL10.eglChooseConfig(display, attributes, stack.mallocPointer(1), count), "eglChooseConfig(probe)")
    count[0] != 0
}

internal fun assertReleased(display: Long) {
    assertNull(EGL10.eglQueryString(display, EGL10.EGL_VERSION))
    assertEquals(EGL10.EGL_NOT_INITIALIZED, EGL10.eglGetError())
}
