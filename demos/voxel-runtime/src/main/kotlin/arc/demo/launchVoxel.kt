package arc.demo

import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.demo.screen.Screen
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

fun launchVoxel(scene: () -> Screen) {
    // Preload factories.
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    val graphicsId = System.getProperty("arc.application", "opengl")
    val defaultWindow = if (graphicsId == OpenGLES.id) "sdl" else "glfw"
    val windowId = System.getProperty("arc.window", defaultWindow).takeUnless { it == "auto" } ?: defaultWindow
    require(windowId == "glfw" || windowId == "sdl") { "Use the triangle module for EGL" }
    require(graphicsId != OpenGLES.id || windowId == "sdl") { "OpenGL ES requires SDL in this scene" }

    ArcRuntime.configure {
        register(defaultWindowDriver(windowId))
        register(Vulkan)
        register(OpenGL)
        if (windowId == "sdl") register(OpenGLES)

        window(windowId)
        graphics(graphicsId)
    }

    val provider = ArcObjectProvider

    // Load extensions.
    val input = if (windowId == "sdl") {
        SdlInputExtension.bootstrap(provider)
    } else {
        WindowInputEngine().also { provider.register<InputEngine.Provider>(it) }
    }
    SimpleModelExtension.bootstrap(provider)
    SimpleFontExtension.bootstrap(provider)
    SimpleDisplayExtension.bootstrap(provider)

    VoxelGame.start(input, scene)
}
