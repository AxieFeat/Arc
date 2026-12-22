package arc.graphics

import arc.model.animation.AnimationClip
import arc.model.animation.AnimationLoopMode
import arc.model.animation.ModelPose

/** Per-playing-group clock. A loop wraps by arithmetic, never one iteration per elapsed cycle. */
internal class SimpleAnimationProcessor(private val clip: AnimationClip, private val target: String) {

    val name get() = clip.name
    private val duration = clip.duration.toDouble()
    private val period = duration + clip.loopDelay
    private var elapsed = -clip.startDelay.toDouble()
    private var lastTime = Float.NaN
    private var complete = false
    var pose = ModelPose.REST
        private set

    init {
        update(0f)
    }

    fun update(delta: Float): Boolean {
        if (complete) return false
        val step = delta.toDouble()
        if (elapsed < 0.0 && step < -elapsed) {
            elapsed += step
            return false
        }
        // Reduce both terms before adding so a huge frame does not erase the existing sub-cycle phase.
        elapsed = if (clip.loop == AnimationLoopMode.LOOP && period > 0.0) {
            val phase = (elapsed % period + step % period) % period
            if (phase < 0.0) phase + period else phase
        } else {
            elapsed + step
        }
        val time = when {
            clip.loop == AnimationLoopMode.LOOP -> {
                elapsed.coerceAtMost(duration).toFloat()
            }
            elapsed < duration -> {
                elapsed.toFloat()
            }
            else -> {
                complete = true
                if (clip.loop == AnimationLoopMode.HOLD_ON_LAST_FRAME) clip.duration else -1f
            }
        }
        if (time == lastTime) return false
        lastTime = time
        val next = if (time < 0f) ModelPose.REST else checkNotNull(clip.sample(target, time))
        if (next == pose) return false
        pose = next
        return true
    }
}
