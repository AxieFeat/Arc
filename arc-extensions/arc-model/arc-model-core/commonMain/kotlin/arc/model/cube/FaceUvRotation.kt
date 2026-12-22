package arc.model.cube

import kotlin.jvm.JvmStatic

/**
 * Clockwise rotation of the image in a cube face's authored UV rectangle. Rotation reorders its four corners;
 * it never expands the rectangle into neighboring atlas tiles.
 *
 * @property quarterTurns Number of clockwise quarter turns.
 */
enum class FaceUvRotation(val quarterTurns: Int) {

    /** Keep the authored UV orientation. */
    NONE(0),

    /** Rotate a quarter turn clockwise. */
    CLOCKWISE_90(1),

    /** Turn the image upside down. */
    HALF_TURN(2),

    /** Rotate a quarter turn counterclockwise. */
    COUNTERCLOCKWISE_90(3);

    /** Canonical clockwise angle in degrees. */
    val degrees: Int get() = quarterTurns * 90

    companion object {

        /**
         * Resolve an authored clockwise angle. Negative values and extra full turns are normalized.
         *
         * @param degrees Finite clockwise angle in degrees, exactly divisible by 90.
         * @return The matching quarter-turn orientation.
         * @throws IllegalArgumentException If the angle is nonfinite or is not a quarter turn.
         */
        @JvmStatic
        fun fromDegrees(degrees: Float): FaceUvRotation {
            if (degrees == 0f) return NONE
            val remainder = degrees % 360f
            require(degrees.isFinite() && remainder % 90f == 0f) { "Face UV rotation must be a finite multiple of 90 degrees: $degrees" }
            return entries[(remainder / 90f).toInt().mod(entries.size)]
        }
    }
}
