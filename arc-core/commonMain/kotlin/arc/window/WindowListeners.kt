package arc.window

import arc.window.WindowInputState.Boundary

internal class WindowListeners {

    private class Listener(val boundary: Boundary, val callback: (WindowEvent) -> Boolean) {

        var active = true
    }

    private var entries = emptyList<Listener>()
    private var order = 0L

    val size get() = entries.size

    fun subscribe(priority: Int, callback: (WindowEvent) -> Boolean): AutoCloseable {
        val entry = Listener(Boundary(priority, ++order), callback)

        // Keep the iteration stable if a callback adds or removes listeners.
        entries = (entries + entry).sortedByDescending { it.boundary.priority }

        return AutoCloseable {
            if (entry.active) {
                entry.active = false
                entries = entries - entry
            }
        }
    }

    fun deliver(event: WindowEvent, boundary: Boundary?): Boundary? {
        val snapshot = entries
        for (index in snapshot.indices) {
            val entry = snapshot[index]
            val layer = entry.boundary
            if (!entry.active || boundary?.allows(layer.priority, layer.order) == false) continue
            if (entry.callback(event) && event !is FocusEvent) return layer
        }

        return null
    }

    fun clear() {
        entries.forEach { it.active = false }
        entries = emptyList()
    }
}
