package arc.math

import arc.ArcObjectProvider
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RayIntersectionTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun rayParametersUseTheOriginalDirectionAndIncludeBoundaryHits() {
        val box = AABB.of(Vector3F.ZERO, Vector3F.ONE)
        val ray = Ray.of(Vector3F(2f, 1f, 0.5f), Vector3F(-2f, 0f, -0f))

        assertEquals(0.5, ray.intersectionParameter(box))
        assertEquals(0.5, ray.intersectionParameter(box, 0.5))
        assertNull(ray.intersectionParameter(box, 0.49))
        assertNull(ray.withDirection(Vector3F.RIGHT).intersectionParameter(box))
        assertNull(ray.withOrigin(Vector3F(2f, 1.1f, 0.5f)).intersectionParameter(box))
        assertEquals(0.0, Ray.ZERO.intersectionParameter(box, 0.0))
        assertNull(Ray.of(Vector3F(2f, 0f, 0f), Vector3F.ZERO).intersectionParameter(box))

        val tangent = Ray.of(Vector3F(-1f, 1f, 0f), Vector3F(1f, -1f, 0f))
        assertEquals(1.0, tangent.intersectionParameter(box))
    }

    @Test
    fun handlesSubnormalDirectionsAndRejectsInvalidInput() {
        val box = AABB.of(Vector3F.ONE, Vector3F.ONE)
        val ray = Ray.of(Vector3F(0f, 1f, 1f), Vector3F(Float.MIN_VALUE, 0f, 0f))

        assertEquals(1.0 / Float.MIN_VALUE.toDouble(), ray.intersectionParameter(box))
        assertNull(ray.withOrigin(Vector3F(Float.NaN, 1f, 1f)).intersectionParameter(box))
        assertNull(ray.intersectionParameter(AABB.of(Vector3F.ONE, Vector3F.ZERO)))
        assertFailsWith<IllegalArgumentException> { ray.intersectionParameter(box, -1.0) }
        assertFailsWith<IllegalArgumentException> { ray.intersectionParameter(box, Double.NaN) }
    }
}
