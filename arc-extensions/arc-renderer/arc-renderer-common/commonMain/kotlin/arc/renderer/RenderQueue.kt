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

internal class RenderQueue(private val stats: RenderStats) {

    private val slots = mutableListOf<Command>()
    private val entries = mutableListOf<Command>()
    private val groups = mutableMapOf<Material, MutableMap<Mesh, Int>>()
    private var nextGroup = 0

    fun clear() {
        for (command in entries) {
            command.geometry = null
            command.surface = null
            command.tint = Color.WHITE
            command.transform = Matrix4.IDENTITY
        }
        entries.clear()
        groups.clear()
        nextGroup = 0
    }

    fun add(view: Matrix4, mesh: Mesh, material: Material, transform: Matrix4, tint: Color) {
        material.requireOpen()
        stats.submitted++
        val bounds = mesh.bounds
        val projected = when {
            view === Matrix4.IDENTITY -> transform
            bounds != null || material.transparent -> view * transform
            else -> null
        }
        if (bounds != null && !bounds.visible(checkNotNull(projected))) {
            stats.culled++
            return
        }

        if (entries.size == slots.size) {
            stats.growths++
            repeat(maxOf(16, slots.size)) { slots.add(Command()) }
            stats.allocatedSlots = slots.size
        }
        val command = slots[entries.size]
        val last = entries.lastOrNull()
        command.geometry = mesh
        command.surface = material
        command.transform = transform
        command.tint = tint
        command.mirrored = mirrored(transform)
        command.group = if (last != null && last.compatible(command)) last.group
        else groups.getOrPut(material) { mutableMapOf() }.getOrPut(mesh) { nextGroup++ }
        if (material.transparent) {
            val m = checkNotNull(projected)
            command.depth = m.v23 / m.v33
        }
        entries.add(command)
    }

    fun sorted(): List<Command> {
        entries.sortWith(ORDER)
        return entries
    }

    private fun mirrored(m: Matrix4): Boolean {
        val x = m.v11 * m.v22 - m.v12 * m.v21
        val y = m.v10 * m.v22 - m.v12 * m.v20
        val z = m.v10 * m.v21 - m.v11 * m.v20
        return m.v00 * x - m.v01 * y + m.v02 * z < 0f
    }

    companion object {

        private val ORDER = Comparator<Command> { a, b ->
            when {
                a.material.transparent != b.material.transparent -> a.material.transparent.compareTo(b.material.transparent)
                a.material.transparent -> b.depth.compareTo(a.depth)
                a.group != b.group -> a.group.compareTo(b.group)
                else -> a.mirrored.compareTo(b.mirrored)
            }
        }
    }
}
