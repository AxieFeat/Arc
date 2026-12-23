package arc.window.sdl

import arc.DriverLifetime
import arc.window.ContextWindow
import arc.window.OpenGLSurfaceRequest
import arc.window.Window
import arc.window.WindowHandler
import org.lwjgl.sdl.SDLVideo
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.NULL

internal class SdlGlWindow(
    name: String,
    handler: WindowHandler,
    width: Int,
    height: Int,
    isResizable: Boolean,
    private val request: OpenGLSurfaceRequest?
) : SdlWindow(name, handler, width, height, isResizable), ContextWindow {

    private var context = NULL
    private var vsync = true

    override var isVsync: Boolean
        get() = vsync
        set(value) {
            if (context != NULL && value != vsync) {
                makeCurrent()
                checkSdl(SDLVideo.SDL_GL_SetSwapInterval(if (value) 1 else 0), "SDL_GL_SetSwapInterval")
            }
            vsync = value
        }

    override fun configureWindow(): Long {
        SDLVideo.SDL_GL_ResetAttributes()
        attribute(SDLVideo.SDL_GL_CONTEXT_MAJOR_VERSION, request?.major ?: 3)
        attribute(SDLVideo.SDL_GL_CONTEXT_MINOR_VERSION, request?.minor ?: 0)
        val profile = if (request == null) SDLVideo.SDL_GL_CONTEXT_PROFILE_ES else SDLVideo.SDL_GL_CONTEXT_PROFILE_CORE
        attribute(SDLVideo.SDL_GL_CONTEXT_PROFILE_MASK, profile)
        attribute(SDLVideo.SDL_GL_DOUBLEBUFFER, 1)

        return SDLVideo.SDL_WINDOW_OPENGL
    }

    private fun attribute(key: Int, value: Int) {
        checkSdl(SDLVideo.SDL_GL_SetAttribute(key, value), "SDL_GL_SetAttribute($key)")
    }

    override fun attachContext(lifetime: DriverLifetime) {
        context = SDLVideo.SDL_GL_CreateContext(handle)
        checkSdl(context != NULL, "SDL_GL_CreateContext")
        lifetime.defer {
            val current = context
            context = NULL
            checkSdl(SDLVideo.SDL_GL_DestroyContext(current), "SDL_GL_DestroyContext")
        }

        makeCurrent()
        // A compositor may enforce its own interval.
        if (!SDLVideo.SDL_GL_SetSwapInterval(if (isVsync) 1 else 0)) {
            MemoryStack.stackPush().use { stack ->
                val interval = stack.mallocInt(1)
                vsync = SDLVideo.SDL_GL_GetSwapInterval(interval) && interval[0] != 0
            }
        }
    }

    private fun makeCurrent() {
        SdlRuntime.checkThread()
        if (SDLVideo.SDL_GL_GetCurrentContext() != context) {
            checkSdl(SDLVideo.SDL_GL_MakeCurrent(handle, context), "SDL_GL_MakeCurrent")
        }
    }

    override fun swapBuffers() {
        checkSdl(SDLVideo.SDL_GL_SwapWindow(handle), "SDL_GL_SwapWindow")
    }

    class Factory(private val request: OpenGLSurfaceRequest?) : Window.Factory {

        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
            return SdlGlWindow(name, handler, width, height, isResizable, request)
        }
    }
}
