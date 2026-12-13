package arc.samples

import arc.Application
import arc.Arc
import arc.ArcRuntime
import arc.DriverConfiguration
import arc.gl.OpenGL
import arc.graphics.FeaturePolicy
import arc.graphics.GraphicsDriver
import arc.shader.ShaderInstance
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import arc.vk.Vulkan
import arc.window.ContextWindow
import arc.window.ExternalContextWindow
import arc.window.SurfaceRequest
import arc.window.VulkanWindow
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowException
import arc.window.WindowHandler
import arc.window.glfw.GLFW
import java.util.Properties

internal fun configureCamera(backend: String) {
    val window = System.getProperty("arc.window", "glfw")

    ArcRuntime.configure {
        register(GLFW)
        register(Vulkan)
        register(OpenGL)

        window(window)
        graphics(backend)
    }
}

internal fun configureDrivers(backend: String, report: Properties) {
    val window = System.getProperty("arc.window", "glfw")
    report["requestedWindow"] = window
    report["requestedGraphics"] = backend

    // Fail after the native window exists, then retry with the real surface adapter.
    val failing = FailingWindowDriver()
    // Keep this fault deterministic even on machines without a Vulkan driver.
    val probe = if (backend == "auto") OpenGL.id else backend
    ArcRuntime.configure { selectDrivers(failing, window, probe) }
    val rejected = Application.find()
    val failure = runCatching { rejected.init() }.exceptionOrNull()
    if (failure !== failing.failure) {
        throw failure ?: error("The failing adapter unexpectedly opened a surface")
    }
    rejected.close()
    check(failing.opened > 0 && failing.opened == failing.closed)
    report["rolledBackWindows"] = failing.closed.toString()
    report["failedProbe"] = probe

    ArcRuntime.configure { selectDrivers(GLFW, window, backend) }
    val selected = Application.find()
    check(selected !== rejected)
    check(runCatching { rejected.init() }.exceptionOrNull() is IllegalStateException)
    verifyConflict(selected)
    report["conflictRejected"] = "true"
}

private fun DriverConfiguration.selectDrivers(driver: WindowDriver, window: String, backend: String) {
    register(driver)
    register(Vulkan)
    register(OpenGL)

    window(window)
    graphics(backend)
    profile(FeaturePolicy.DISABLED)
    feature("scopedPass", FeaturePolicy.REQUIRED) { it.scopedPass }
    feature("disabled") { error("Disabled feature was probed") }
}

private fun verifyConflict(application: Application) {
    val shader = Arc.single<ShaderInstance.Factory>()
    val window = Arc.single<Window.Factory>()
    val conflicting = object : GraphicsDriver by OpenGL {

        override fun register(provider: ObjectProvider) {
            OpenGL.register(provider)
            provider.register(window)
        }
    }

    val conflict = runCatching {
        ArcRuntime.configure {
            window(GLFW)
            graphics(conflicting)
        }
    }
    check(conflict.exceptionOrNull() is IllegalArgumentException)
    check(Application.find() === application)
    check(Arc.single<ShaderInstance.Factory>() === shader && Arc.single<Window.Factory>() === window)
}

internal fun Application.verifyDrivers(report: Properties) {
    check(window.backend.name == GLFW.id && ArcRuntime.enabledFeatures == setOf("scopedPass"))
    val result = runCatching { ArcRuntime.configure { window(GLFW) } }
    check(result.exceptionOrNull() is IllegalStateException && Application.find() === this)
    report["liveChangeRejected"] = "true"

    if (backend.name == OpenGL.id) {
        var polls = 0
        val host = ExternalContextWindow(window, poll = { polls++ })
        host.create()
        host.pollEvents()
        host.swapBuffers()
        host.close()
        check(polls == 1 && host.events === window.events)
        report["externalWindowPreserved"] = "true"
    }
}

private class FailingWindowDriver : WindowDriver {

    override val id = GLFW.id
    val failure = WindowException("Simulated surface creation failure")
    var opened = 0
    var closed = 0

    override fun factory(request: SurfaceRequest): Window.Factory? {
        val factory = GLFW.factory(request) ?: return null
        return object : Window.Factory {
            override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
                val window = factory.create(name, handler, width, height, isResizable)
                return when (window) {
                    is VulkanWindow -> object : VulkanWindow by window {
                        override fun createSurface(instance: Long): Long = reject()
                        override fun close() = release(window)
                    }
                    is ContextWindow -> object : ContextWindow by window {
                        override fun create() {
                            window.create()
                            reject()
                        }

                        override fun close() = release(window)
                    }
                    else -> error("Unsupported test adapter")
                }
            }
        }
    }

    private fun reject(): Nothing {
        opened++
        throw failure
    }

    private fun release(window: Window) {
        window.close()
        closed++
    }
}
