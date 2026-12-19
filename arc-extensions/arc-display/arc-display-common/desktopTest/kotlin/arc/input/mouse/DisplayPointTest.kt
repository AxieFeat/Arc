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
    fun mapsCornersAndTransformedCenter() {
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
    fun rejectsParallelBehindOutsideAndDegenerate() {
        val origin = Vector3F(2f, 2f, 1f)
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F(1f, 0f, 0f), 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, origin, Vector3F(0f, 0f, 1f), 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane, Vector3F(-1f, 5f, 1f), forward, 200, 100))
        assertEquals(OUTSIDE, displayPoint(plane.scaled(0f, 1f, 1f), origin, forward, 200, 100))
    }
}
