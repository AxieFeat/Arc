package arc.graphics

import java.util.ServiceLoader

/**
 * Resolve an optional desktop driver without linking its native library into other profiles.
 *
 * @param id Identifier to resolve.
 *
 * @return Registered graphics driver with the requested identifier.
 */
fun defaultGraphicsDriver(id: String): GraphicsDriver {
    val matches = ServiceLoader.load(GraphicsDriver::class.java).filter { it.id == id }
    check(matches.isNotEmpty()) { "Missing graphics driver '$id'. Add arc-$id or configure a graphics driver explicitly" }
    check(matches.size == 1) { "Multiple graphics drivers registered as '$id'" }
    return matches.single()
}
