package arc.samples

import arc.window.SurfaceRequest
import arc.window.Window
import arc.window.WindowDriver
import arc.window.WindowHandler

internal object TestWindowDriver : WindowDriver, Window.Factory {

    override val id = "test"

    override fun factory(request: SurfaceRequest) = this

    override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
        error("Driver selection must not open a window")
    }
}
