package arc.model.animation

import korlibs.math.geom.Vector3F

/**
 * Immutable, random-access sampling of a model animation. Construction snapshots and sorts each target/channel
 * once. A declared duration of zero is inferred from the last key. Duplicate times in a target/channel, nonfinite
 * values, negative times and keys beyond a positive declared duration are rejected before the clip can be played.
 *
 * @param animation Source data, not retained after compilation.
 */
class AnimationClip(animation: Animation) {

    /** Source animation name. */
    val name = animation.name

    /** Playback behavior after [duration]. Random-access sampling itself never loops. */
    val loop = animation.loop

    /** Initial delay in seconds. */
    val startDelay = animation.startDelay

    /** Time in seconds to hold the final pose between loop cycles. */
    val loopDelay = animation.loopDelay

    /** Clip duration in seconds, including any hold after its last key. */
    val duration: Float

    private val tracks: Map<String, AnimationTrack>

    /** Names of the groups addressed by this clip. */
    val targets: Set<String> get() = tracks.keys

    init {
        val declared = animation.duration
        require(listOf(declared, startDelay, loopDelay).all { it.isFinite() && it >= 0f }) { "Invalid animation timing" }
        tracks = buildMap {
            for ((target, animators) in animation.animators.groupBy { it.target }) {
                put(target, AnimationTrack(animators.flatMap { it.keyframes }))
            }
        }
        val last = tracks.values.maxOfOrNull { it.end } ?: 0f
        require(declared == 0f || declared >= last) { "Animation key at $last exceeds duration $declared" }
        duration = if (declared == 0f) last else declared
    }

    /**
     * Sample one group at clip-local [time], clamped to the clip ends. Start/loop delays belong to playback,
     * not sampling. Missing channels use the rest value; a first key after zero interpolates from rest.
     * Each key's interpolation selects the segment **ending** at that key. The last key remains held.
     *
     * @param target Exact model group name.
     * @param time Finite clip-local time in seconds.
     * @return Local pose, or null if the clip has no such target.
     */
    fun sample(target: String, time: Float): ModelPose? {
        require(time.isFinite()) { "Nonfinite animation sample time" }
        return tracks[target]?.sample(time.coerceIn(0f, duration))
    }
}

private class AnimationTrack(keys: List<Keyframe>) {

    private val channels = keys.groupBy { it.channel }.mapValues { (channel, frames) ->
        AnimationCurve(if (channel == AnimationChannel.SCALE) Vector3F.ONE else Vector3F.ZERO, frames)
    }
    private val position = channels[AnimationChannel.POSITION]
    private val rotation = channels[AnimationChannel.ROTATION]
    private val scale = channels[AnimationChannel.SCALE]
    val end = channels.values.maxOfOrNull { it.end } ?: 0f

    fun sample(time: Float) = ModelPose(
        position?.sample(time) ?: Vector3F.ZERO,
        rotation?.sample(time) ?: Vector3F.ZERO,
        scale?.sample(time) ?: Vector3F.ONE
    )
}
