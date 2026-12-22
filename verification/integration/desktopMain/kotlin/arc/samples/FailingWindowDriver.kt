package arc.samples

import arc.window.ContextWindow
import arc.window.SurfaceRequest
import arc.window.VulkanWindow
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowException
import arc.window.WindowHandler

internal class FailingWindowDriver : WindowDriver {

    override val id = testWindow.id
    val failure = WindowException("Simulated surface creation failure")
    var opened = 0
    var closed = 0

    override fun factory(request: SurfaceRequest): Window.Factory? {
        val factory = testWindow.factory(request) ?: return null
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
