package arc.model.animation

import korlibs.math.geom.Vector3F

/**
 * Absolute cubic Bézier control values for the segment ending at a keyframe. Time progresses uniformly along the curve.
 *
 * @property first Control value leaving the previous key (or rest pose).
 * @property second Control value approaching the destination key.
 */
data class AnimationBezier(val first: Vector3F, val second: Vector3F) {

    init {
        require(first.hasFiniteComponents() && second.hasFiniteComponents()) { "Nonfinite animation control point" }
    }
}

internal fun Vector3F.hasFiniteComponents() = x.isFinite() && y.isFinite() && z.isFinite()
