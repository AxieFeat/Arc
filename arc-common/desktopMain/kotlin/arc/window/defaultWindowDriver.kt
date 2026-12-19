package arc.window

import java.util.ServiceLoader

/**
 * Compatibility path for desktop preload(). Explicit driver selection needs no service lookup.
 *
 * @param id Identifier to resolve.
 *
 * @return Registered window driver with the requested identifier.
 */
fun defaultWindowDriver(id: String): WindowDriver {
    val matches = ServiceLoader.load(WindowDriver::class.java).filter { it.id == id }
    check(matches.isNotEmpty()) { "Missing window driver '$id'. Add arc-$id or configure a window driver explicitly" }
    check(matches.size == 1) { "Multiple window drivers registered as '$id'" }
    return matches.single()
}
