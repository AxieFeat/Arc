package arc.renderer

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import arc.util.Color
import korlibs.math.geom.Matrix4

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
            command.depth = checkNotNull(projected).transparentDepth(bounds)
        }
        entries.add(command)
    }

    fun sorted(): List<Command> {
        entries.sortWith(ORDER)
        return entries
    }

    private fun Matrix4.transparentDepth(bounds: MeshBounds?): Float {
        val clipZ: Float
        val clipW: Float
        if (bounds == null) {
            clipZ = v23
            clipW = v33
        } else {
            // Halving before addition keeps finite endpoints from overflowing.
            val x = bounds.min.x * 0.5f + bounds.max.x * 0.5f
            val y = bounds.min.y * 0.5f + bounds.max.y * 0.5f
            val z = bounds.min.z * 0.5f + bounds.max.z * 0.5f
            clipZ = v20 * x + v21 * y + v22 * z + v23
            clipW = v30 * x + v31 * y + v32 * z + v33
            if (clipW <= 0f) return -Float.MAX_VALUE
        }
        val depth = clipZ / clipW
        return when {
            !clipW.isFinite() || !depth.isFinite() -> -Float.MAX_VALUE
            depth == 0f -> 0f // Signed zero denotes one depth and must keep submission order.
            else -> depth
        }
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
