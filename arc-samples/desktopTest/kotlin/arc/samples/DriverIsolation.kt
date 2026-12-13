package arc.samples

import arc.Application
import arc.Arc
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.gl.OpenGL
import arc.graphics.GraphicsDriver
import arc.shader.ShaderInstance
import arc.vk.Vulkan
import arc.window.SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowHandler

/**
 * Runs in a separate JVM with both the GLFW driver and the LWJGL GLFW binding removed.
 */
fun main() {
    val loader = WindowDriver::class.java.classLoader
    check(loader.getResource("arc/window/glfw/GLFW.class") == null)
    check(loader.getResource("org/lwjgl/glfw/GLFW.class") == null)

    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    ArcRuntime.catalog.register(TestWindowDriver)
    ArcRuntime.catalog.register(OpenGL)
    ArcRuntime.catalog.register(Vulkan)

    select(OpenGL)
    val application = Application.find()
    val shader = Arc.single<ShaderInstance.Factory>()
    val conflict = runCatching { ArcRuntime.configure { window("missing") } }
    check(conflict.exceptionOrNull() is IllegalStateException && application === Application.find())

    select(Vulkan)
    check(shader !== Arc.single<ShaderInstance.Factory>())
    check(application !== Application.find())
    check(runCatching { application.init() }.exceptionOrNull() is IllegalStateException)

    select(OpenGL)
    check(shader === Arc.single<ShaderInstance.Factory>())
    check(Arc.single<Window.Factory>() === TestWindowDriver)
}

private fun select(driver: GraphicsDriver) {
    ArcRuntime.configure {
        window(TestWindowDriver.id)
        graphics(driver.id)
    }
    check(Application.find().backend.name == driver.id)
}

private object TestWindowDriver : WindowDriver, Window.Factory {

    override val id = "test"

    override fun factory(request: SurfaceRequest) = this

    override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
        error("Driver selection must not open a window")
    }
}
