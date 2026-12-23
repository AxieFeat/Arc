package arc.math

/**
 * Finds the first parameter `t` in the closed interval `[0, maxParameter]` for which
 * `origin + direction * t` lies in [box]. The ray and box must use the same coordinate system.
 * The direction does not have to be normalized: only a unit direction gives `t` in world-distance units.
 *
 * A ray on or inside the box returns zero, including a stationary ray. A tangential hit counts.
 * Nonfinite coordinates, inverted bounds and misses return null. Computations use double precision
 * so even a tiny nonzero float direction is not mistaken for a parallel ray.
 *
 * @param box Axis-aligned bounds to intersect.
 * @param maxParameter Inclusive upper limit, or positive infinity for an unbounded ray.
 * @return First forward hit parameter, or null when the closed interval does not meet the box.
 * @throws IllegalArgumentException If [maxParameter] is negative or NaN.
 */
fun Ray.intersectionParameter(box: AABB, maxParameter: Double = Double.POSITIVE_INFINITY): Double? {
    require(maxParameter >= 0.0) { "Maximum ray parameter must be nonnegative" }

    val start = origin
    val delta = direction
    val minimum = box.min
    val maximum = box.max
    var entry = 0.0
    var exit = maxParameter
    for (axis in 0..2) {
        val low = minimum[axis].toDouble()
        val high = maximum[axis].toDouble()
        val coordinate = start[axis].toDouble()
        val step = delta[axis].toDouble()
        if (!low.isFinite() || !high.isFinite() || low > high) return null
        if (!coordinate.isFinite() || !step.isFinite()) return null
        if (step == 0.0) {
            if (coordinate < low || coordinate > high) return null
            continue
        }

        val first = (low - coordinate) / step
        val second = (high - coordinate) / step
        entry = maxOf(entry, minOf(first, second))
        exit = minOf(exit, maxOf(first, second))
        if (entry > exit) return null
    }
    return entry
}
