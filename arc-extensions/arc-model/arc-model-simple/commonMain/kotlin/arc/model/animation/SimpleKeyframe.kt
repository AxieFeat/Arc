package arc.model.animation

import arc.util.InterpolationMode
import korlibs.math.geom.Vector3F

internal data class SimpleKeyframe(
    override val channel: AnimationChannel = AnimationChannel.POSITION,
    override val interpolation: InterpolationMode = InterpolationMode.LINEAR,
    override val time: Float = 1f,
    override val dataPoints: Vector3F = Vector3F(0f, 0f, 0f),
    override val bezierControls: AnimationBezier? = null
) : Keyframe {

    override fun copy(): Keyframe {
        return SimpleKeyframe(channel, interpolation, time, dataPoints, bezierControls)
    }

    class Builder : Keyframe.Builder {

        private var channel = AnimationChannel.POSITION
        private var interpolation = InterpolationMode.LINEAR
        private var bezierControls: AnimationBezier? = null
        private var time = 0f
        private var dataPoints = Vector3F(0f, 0f, 0f)

        override fun setChannel(channel: AnimationChannel): Keyframe.Builder {
            this.channel = channel

            return this
        }

        override fun setInterpolation(interpolation: InterpolationMode): Keyframe.Builder {
            this.interpolation = interpolation
            if (interpolation != InterpolationMode.BEZIER) bezierControls = null

            return this
        }

        override fun setBezierControls(controls: AnimationBezier): Keyframe.Builder {
            interpolation = InterpolationMode.BEZIER
            bezierControls = controls
            return this
        }

        override fun setTime(time: Float): Keyframe.Builder {
            this.time = time

            return this
        }

        override fun setDataPoints(x: Float, y: Float, z: Float): Keyframe.Builder {
            dataPoints = Vector3F(x, y, z)

            return this
        }

        override fun build(): Keyframe {
            return SimpleKeyframe(channel, interpolation, time, dataPoints, bezierControls)
        }
    }
}
