package arc.model.animation

import arc.Arc.factory
import arc.annotations.ImmutableType
import arc.util.InterpolationMode
import arc.util.pattern.Copyable
import arc.annotations.InternalApi
import kotlin.jvm.JvmStatic
import korlibs.math.geom.Vector3F

/**
 * This interface represents keyframe of animation.
 */
@ImmutableType
interface Keyframe : Copyable<Keyframe> {

    /**
     * Channel of this keyframe.
     */
    val channel: AnimationChannel

    /**
     * Mode of interpolation for elements changing.
     */
    val interpolation: InterpolationMode

    /**
     * Time after animation start when this frame will be executed in seconds.
     */
    val time: Float

    /**
     * Points for changing elements.
     */
    val dataPoints: Vector3F

    /** Optional absolute controls for the incoming cubic Bézier segment; missing controls use the segment endpoints. */
    val bezierControls: AnimationBezier? get() = null

    @InternalApi
    interface Builder : arc.util.pattern.Builder<Keyframe> {

        fun setChannel(channel: AnimationChannel): Builder
        fun setInterpolation(interpolation: InterpolationMode): Builder
        fun setTime(time: Float): Builder

        /** Select Bézier interpolation with custom controls, if supported by this provider. */
        fun setBezierControls(controls: AnimationBezier): Builder {
            throw UnsupportedOperationException("Custom animation Bézier controls are unavailable")
        }

        fun setDataPoints(dataPoints: Vector3F): Builder = setDataPoints(dataPoints.x, dataPoints.y, dataPoints.z)
        fun setDataPoints(x: Float, y: Float, z: Float): Builder
    }

    companion object {

        /**
         * Create new instance of [Keyframe] via builder.
         *
         * @return New instance of [Builder].
         */
        @JvmStatic
        fun builder(): Builder {
            return factory<Builder>()
        }
    }
}
