package arc.input.mouse

import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import kotlin.test.Test
import kotlin.test.assertEquals

@Suppress("MagicNumber") // Each input is a world-space probe on a 200 by 100 pixel display.
class DisplayPointTest {

    private val forward = Vector3F(0f, 0f, -1f)
    private val plane = Matrix4.IDENTITY

    @Test
    fun mapsTransformedCorners() {
        assertEquals(Vector2F(0f, 0f), displayPoint(plane, Vector3F(0f, 10f, 1f), forward, 200, 100))
        assertEquals(Vector2F(199f, 99f), displayPoint(plane, Vector3F(20f, 0f, 1f), forward, 200, 100))

        val model = Matrix4.fromRows(
            0f, -2f, 0f, 6f,
            1f, 0f, 0f, 2f,
            0f, 0f, 1f, -2f,
            0f, 0f, 0f, 1f
        )
        assertEquals(Vector2F(100f, 50f), displayPoint(model, Vector3F(-4f, 12f, 1f), forward, 200, 100))
    }

    @Test
    fun rejectsMissesAndDegeneracy() {
        val origin = Vector3F(2f, 2f, 1f)
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F(1f, 0f, 0f), 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F(0f, 0f, 1f), 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, Vector3F(-1f, 5f, 1f), forward, 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane.scaled(0f, 1f, 1f), origin, forward, 200, 100))
    }

    @Test
    fun handlesFiniteScaleExtremes() {
        for (scale in listOf(Float.MIN_VALUE, 1e-20f, 1e20f, Float.MAX_VALUE / 32f)) {
            val model = plane.scaled(scale, scale, 1f)
            val origin = Vector3F(10f * scale, 5f * scale, scale)
            assertEquals(Vector2F(100f, 50f), displayPoint(model, origin, Vector3F(0f, 0f, -scale), 200, 100))
        }
        // The entire right edge does not fit in Float coordinates, but the left edge does.
        val wide = plane.scaled(Float.MAX_VALUE, Float.MAX_VALUE, 1f)
        assertEquals(Vector2F(0f, 99f), displayPoint(wide, Vector3F(0f, 0f, 1f), forward, 200, 100))
    }

    @Test
    fun rejectsNonfiniteInputs() {
        val origin = Vector3F(2f, 2f, 1f)
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F.ZERO, 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F(0f, 0f, Float.NaN), 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, Vector3F(2f, 2f, Float.POSITIVE_INFINITY), forward, 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, origin, forward, 0, 100))
    }

    @Test
    fun mapsObliqueRayOntoShear() {
        val model = Matrix4.fromRows(
            -1f, 2f, 0f, 4f,
            1f, 1f, 0f, -1f,
            0f, 1f, 1f, 2f,
            0f, 0f, 0f, 1f
        )
        // World image of local (5, 5, 0) is (9, 9, 7).
        val origin = Vector3F(7f, 13f, 15f)
        val direction = Vector3F(1f, -2f, -4f)
        assertEquals(Vector2F(50f, 50f), displayPoint(model, origin, direction, 200, 100))
    }
}
