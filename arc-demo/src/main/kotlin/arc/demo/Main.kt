package arc.demo

import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.audio.AlAudioExtension
import arc.display.SimpleDisplayExtension
import arc.font.SimpleFontExtension
import arc.gl.OpenGL
import arc.gles.OpenGLES
import arc.input.InputEngine
import arc.input.WindowInputEngine
import arc.model.SimpleModelExtension
import arc.util.provider.register
import arc.vk.Vulkan
import arc.window.defaultWindowDriver
import arc.window.glfw.GLFW

fun main() {
    // Preload factories.
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    val windowId = System.getProperty("arc.window", "glfw")
    val graphicsId = System.getProperty("arc.application", "opengl")
    val triangle = windowId == "egl" || graphicsId == OpenGLES.id
    ArcRuntime.configure {
        register(GLFW)
        register(Vulkan)
        register(OpenGL)
        if (triangle) {
            register(defaultWindowDriver("egl"))
            register(OpenGLES)
        }

        window(windowId)
        graphics(graphicsId)
    }

    // The terrain shaders require desktop GLSL. Use the existing ES shaders for EGL.
    if (triangle) {
        runTriangle()
        return
    }

    val provider = ArcObjectProvider

    // Load extensions.
    val input = WindowInputEngine()
    provider.register<InputEngine.Provider>(input)
    AlAudioExtension.bootstrap(provider)
    SimpleModelExtension.bootstrap(provider)
    SimpleFontExtension.bootstrap(provider)
    SimpleDisplayExtension.bootstrap(provider)

    VoxelGame.start(input)
}
