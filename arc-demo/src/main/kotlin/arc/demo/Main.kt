package arc.demo

import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.audio.AlAudioExtension
import arc.display.SimpleDisplayExtension
import arc.font.SimpleFontExtension
import arc.gl.OpenGL
import arc.gles.OpenGLES
import arc.input.InputEngine
import arc.input.SdlInputExtension
import arc.input.WindowInputEngine
import arc.model.SimpleModelExtension
import arc.util.provider.register
import arc.vk.Vulkan
import arc.window.defaultWindowDriver

fun main() {
    // Preload factories.
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    val windowId = System.getProperty("arc.window", "glfw")
    val graphicsId = System.getProperty("arc.application", "opengl")
    val triangle = windowId == "egl" || graphicsId == OpenGLES.id
    val defaultWindow = if (triangle) "egl" else "glfw"
    ArcRuntime.configure {
        register(defaultWindowDriver(if (windowId == "auto") defaultWindow else windowId))
        register(Vulkan)
        register(OpenGL)
        if (triangle) register(OpenGLES)

        window(windowId)
        graphics(graphicsId)
    }

    // EGL runs the headless triangle. SDL uses the same terrain with the embedded shader profile.
    if (triangle && windowId != "sdl") {
        runTriangle()
        return
    }

    val provider = ArcObjectProvider

    // Load extensions.
    val input = if (windowId == "sdl") {
        SdlInputExtension.bootstrap(provider)
    } else {
        WindowInputEngine().also { provider.register<InputEngine.Provider>(it) }
    }
    AlAudioExtension.bootstrap(provider)
    SimpleModelExtension.bootstrap(provider)
    SimpleFontExtension.bootstrap(provider)
    SimpleDisplayExtension.bootstrap(provider)

    VoxelGame.start(input)
}
