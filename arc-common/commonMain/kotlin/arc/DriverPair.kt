package arc

import arc.graphics.GraphicsDriver
import arc.window.Window

internal class DriverPair(val window: String, val graphics: GraphicsDriver, val factory: Window.Factory) {

    override fun toString() = "$window + ${graphics.id}"
}
