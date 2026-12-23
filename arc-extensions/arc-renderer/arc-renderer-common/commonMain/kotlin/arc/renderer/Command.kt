package arc.renderer

import arc.graphics.vertex.Mesh
import arc.util.Color
import korlibs.math.geom.Matrix4

internal class Command {

    var geometry: Mesh? = null
    var surface: Material? = null
    val mesh get() = checkNotNull(geometry)
    val material get() = checkNotNull(surface)
    var tint = Color.WHITE
    var transform = Matrix4.IDENTITY
    var depth = 0f
    var mirrored = false
    var group = 0

    fun compatible(other: Command) = mesh === other.mesh && material === other.material && mirrored == other.mirrored
}
