package arc

import arc.graphics.GraphicsDriver
import arc.window.Window
import arc.window.WindowDriver

/**
 * A catalog contains descriptors only. No driver starts until Application.init().
 * In automatic mode the order of registration determines the order of attempts.
 */
class DriverCatalog {

    private val windows = linkedMapOf<String, WindowDriver>()
    private val graphics = linkedMapOf<String, GraphicsDriver>()

    fun register(driver: WindowDriver) {
        windows.add(driver.id, driver)
    }

    fun register(driver: GraphicsDriver) {
        graphics.add(driver.id, driver)
    }

    private fun <T : Any> MutableMap<String, T>.add(id: String, driver: T) {
        require(id.isNotBlank() && id != AUTO && id == id.trim()) { "Invalid driver ID '$id'" }
        require(id !in this || this[id] === driver) { "Duplicate driver ID '$id'" }
        this[id] = driver
    }

    internal fun copy(): DriverCatalog {
        val catalog = DriverCatalog()
        catalog.windows.putAll(windows)
        catalog.graphics.putAll(graphics)
        return catalog
    }

    internal fun resolve(window: String, renderer: String, log: (String) -> Unit): List<DriverPair> {
        val selectedWindows = windows.select(window, "window")
        val selectedGraphics = graphics.select(renderer, "graphics")
        val pairs = mutableListOf<DriverPair>()
        for (driver in selectedGraphics) {
            for (host in selectedWindows) {
                val factory = host.factory(driver.surface)
                if (factory == null) {
                    log("Skipping ${host.id} + ${driver.id}, unsupported presentation surface")
                } else {
                    pairs += DriverPair(host.id, driver, factory)
                }
            }
        }
        require(pairs.isNotEmpty()) { "No compatible surface for window '$window' and graphics '$renderer'" }
        return pairs
    }

    private fun <T> Map<String, T>.select(id: String, kind: String): Collection<T> {
        if (id == AUTO) return values
        val driver = get(id) ?: error("Unknown $kind driver '$id'. Registered drivers: ${keys.joinToString()}")
        return listOf(driver)
    }

    internal companion object {

        const val AUTO = "auto"
    }
}

internal class DriverPair(val window: String, val graphics: GraphicsDriver, val factory: Window.Factory) {

    override fun toString() = "$window + ${graphics.id}"
}
