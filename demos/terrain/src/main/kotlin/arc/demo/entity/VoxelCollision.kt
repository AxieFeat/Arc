package arc.demo.entity

import korlibs.math.geom.Vector3F
import kotlin.math.ceil
import kotlin.math.floor

internal class VoxelCollision(private val solid: (Int, Int, Int) -> Boolean) {

    // Resolve axes in order so touching a wall still allows sliding along it.
    fun move(position: Vector3F, delta: Vector3F): Vector3F {
        val x = resolve(position, delta.x, Vector3F(1f, 0f, 0f))
        val z = resolve(x, delta.z, Vector3F(0f, 0f, 1f))

        return resolve(z, delta.y, Vector3F(0f, 1f, 0f))
    }

    private fun resolve(start: Vector3F, distance: Float, axis: Vector3F): Vector3F {
        if (distance == 0f) return start
        val end = start + axis * distance
        if (!collides(end)) return end

        // The player limits each step to less than one cell, even at terminal velocity.
        var free = 0f
        var blocked = distance
        repeat(SEARCH_STEPS) {
            val middle = (free + blocked) * 0.5f
            if (collides(start + axis * middle)) blocked = middle else free = middle
        }

        return start + axis * free
    }

    private fun collides(position: Vector3F): Boolean {
        val minX = floor(position.x - RADIUS).toInt()
        val minY = floor(position.y).toInt()
        val minZ = floor(position.z - RADIUS).toInt()
        val maxX = ceil(position.x + RADIUS).toInt()
        val maxY = ceil(position.y + HEIGHT).toInt()
        val maxZ = ceil(position.z + RADIUS).toInt()

        for (x in minX until maxX) {
            for (y in minY until maxY) {
                for (z in minZ until maxZ) {
                    if (solid(x, y, z)) return true
                }
            }
        }

        return false
    }

    private companion object {

        const val RADIUS = 0.6f
        const val HEIGHT = 1.79f
        const val SEARCH_STEPS = 12
    }
}
