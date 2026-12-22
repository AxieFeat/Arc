package arc.model.animation

import arc.util.InterpolationMode
import korlibs.math.geom.Vector3F

internal class AnimationCurve(private val rest: Vector3F, keys: List<Keyframe>) {

    private class Frame(key: Keyframe) {

        val time = key.time
        val value = key.dataPoints
        val mode = key.interpolation
        val controls = key.bezierControls

        init {
            require(time.isFinite() && time >= 0f && value.hasFiniteComponents()) { "Invalid animation key at $time" }
            require(controls == null || mode == InterpolationMode.BEZIER) { "Only Bézier keys accept control points" }
        }
    }

    private val frames = keys.map(::Frame).sortedBy { it.time }
    val end = frames.last().time

    init {
        for (index in 1 until frames.size) {
            require(frames[index - 1].time < frames[index].time) { "Duplicate animation key at ${frames[index].time}" }
        }
    }

    fun sample(time: Float): Vector3F {
        if (time >= end) return frames.last().value
        var low = 0
        var high = frames.lastIndex
        while (low < high) {
            val middle = low + (high - low) / 2
            if (frames[middle].time < time) low = middle + 1 else high = middle
        }
        val next = frames[low]
        if (time == next.time) return next.value
        val previous = frames.getOrNull(low - 1)
        val from = previous?.value ?: rest
        val start = previous?.time?.toDouble() ?: 0.0
        val fraction = (time.toDouble() - start) / (next.time - start)
        return when (next.mode) {
            InterpolationMode.STEP -> from
            InterpolationMode.LINEAR -> lerp(from, next.value, fraction)
            InterpolationMode.SMOOTH -> lerp(from, next.value, fraction * fraction * (3 - 2 * fraction))
            InterpolationMode.BEZIER -> bezier(from, next.value, next.controls, fraction)
        }
    }

    private fun lerp(from: Vector3F, to: Vector3F, fraction: Double): Vector3F {
        val before = 1 - fraction
        return Vector3F(
            (before * from.x + fraction * to.x).toFloat(),
            (before * from.y + fraction * to.y).toFloat(),
            (before * from.z + fraction * to.z).toFloat()
        )
    }

    private fun bezier(from: Vector3F, to: Vector3F, controls: AnimationBezier?, time: Double): Vector3F {
        val first = controls?.first ?: from
        val second = controls?.second ?: to
        val inverse = 1 - time
        val start = inverse * inverse * inverse
        val left = 3 * inverse * inverse * time
        val right = 3 * inverse * time * time
        val end = time * time * time
        return Vector3F(
            (start * from.x + left * first.x + right * second.x + end * to.x).toFloat(),
            (start * from.y + left * first.y + right * second.y + end * to.y).toFloat(),
            (start * from.z + left * first.z + right * second.z + end * to.z).toFloat()
        )
    }
}
