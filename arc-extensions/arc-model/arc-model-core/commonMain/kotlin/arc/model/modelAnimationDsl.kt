package arc.model

import arc.model.animation.Animation
import arc.model.animation.AnimationBezier
import arc.model.animation.AnimationChannel
import arc.model.animation.AnimationLoopMode
import arc.model.animation.Animator
import arc.model.animation.Keyframe
import arc.util.InterpolationMode
import korlibs.math.geom.Vector3F

/**
 * Build a named clip and append it only after [configure] returns successfully.
 *
 * @param name Model-local animation name.
 * @param duration Seconds, or zero to infer duration from the last key.
 * @param loop Behavior when playback reaches its end.
 * @param configure Target tracks, delays and other animation properties.
 */
fun Model.Builder.animation(
    name: String,
    duration: Float = 0f,
    loop: AnimationLoopMode = AnimationLoopMode.LOOP,
    configure: @ModelDsl Animation.Builder.() -> Unit
) {
    addAnimation(Animation.builder().setName(name).setDuration(duration).setLoop(loop).apply(configure).build())
}

/**
 * Add a track for a named group. Separate tracks for a target may use different channels or key times.
 *
 * @param group Exact model group name.
 * @param configure Keys to add to this track.
 */
fun Animation.Builder.track(group: String, configure: @ModelDsl Animator.Builder.() -> Unit) {
    addAnimator(Animator.builder().setTarget(group).apply(configure).build())
}

/**
 * Append one key. Interpolation describes the incoming segment, not the segment leaving this key.
 *
 * @param channel Transform component to animate.
 * @param time Clip-local seconds.
 * @param value Translation in model units, rotation in degrees or dimensionless scale.
 * @param interpolation How to reach this value from the preceding key (or rest).
 * @param controls Optional absolute control values for cubic Bézier interpolation.
 */
fun Animator.Builder.key(
    channel: AnimationChannel,
    time: Float,
    value: Vector3F,
    interpolation: InterpolationMode = InterpolationMode.LINEAR,
    controls: AnimationBezier? = null
) {
    require(time.isFinite() && time >= 0f && value.x.isFinite() && value.y.isFinite() && value.z.isFinite()) { "Invalid animation key" }
    require(controls == null || interpolation == InterpolationMode.BEZIER) { "Only Bézier keys accept control points" }
    val key = Keyframe.builder().setChannel(channel).setTime(time).setDataPoints(value).setInterpolation(interpolation)
    if (controls != null) key.setBezierControls(controls)
    addKeyframe(key.build())
}
