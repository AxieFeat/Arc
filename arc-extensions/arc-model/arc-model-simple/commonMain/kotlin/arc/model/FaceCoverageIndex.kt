package arc.model

import arc.model.cube.Cube
import korlibs.math.geom.Vector3F

/** Per-cull broad phase. Immutable only during this call; a second cull always sees translated or replaced cubes. */
internal class FaceCoverageIndex private constructor(bounds: List<Bounds>) {

    private class Bounds(val source: Cube, val from: Vector3F, val to: Vector3F)

    private class Planes(bounds: List<Bounds>, face: Face) {

        private val sorted = bounds.sortedWith { left, right -> face.plane(left.from, left.to).compareTo(face.plane(right.from, right.to)) }
        private val positions = FloatArray(sorted.size) { index -> sorted[index].let { face.plane(it.from, it.to) } }

        fun covers(cube: Cube, face: Face): Boolean {
            val from = cube.from
            val to = cube.to
            val query = face.plane(from, to)
            var low = 0
            var high = positions.size
            while (low < high) {
                val middle = low + (high - low) / 2
                if (query - positions[middle] > FACE_EPSILON) low = middle + 1 else high = middle
            }
            // Compare differences, rather than rounding query ± epsilon to a different float near the cutoff.
            for (index in low until positions.size) {
                if (positions[index] - query > FACE_EPSILON) return false
                val other = sorted[index]
                if (other.source !== cube && face.coveredBy(from, to, other.from, other.to)) return true
            }
            return false
        }
    }

    private val planes = Face.entries.map { Planes(bounds, it.opposingFace()) }

    fun covers(cube: Cube, face: Face): Boolean = cube.rotation.lengthSquared == 0f && planes[face.ordinal].covers(cube, face)

    companion object {

        private const val MIN_INDEX_SIZE = 32

        fun create(cubes: List<Cube>): FaceCoverageIndex? {
            if (cubes.size < MIN_INDEX_SIZE) return null
            val bounds = ArrayList<Bounds>(cubes.size)
            for (cube in cubes) {
                if (cube.rotation.lengthSquared != 0f) continue
                val from = cube.from
                val to = cube.to
                if (!validAxis(from.x, to.x) || !validAxis(from.y, to.y) || !validAxis(from.z, to.z)) return null
                bounds.add(Bounds(cube, from, to))
            }
            return if (bounds.size >= MIN_INDEX_SIZE) FaceCoverageIndex(bounds) else null
        }

        private fun validAxis(from: Float, to: Float) = from.isFinite() && to.isFinite() && from <= to
    }
}
