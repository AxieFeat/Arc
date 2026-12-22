package arc.math

import arc.ArcObjectProvider
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class RayTriangleIntersectionTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun reportsBarycentricWeights() {
        val first = Vector3F.ZERO
        val second = Vector3F(1f, 0f, 0f)
        val third = Vector3F(0f, 1f, 0f)
        val ray = Ray.of(Vector3F(0.25f, 0.5f, 1f), Vector3F(0f, 0f, -2f))
        val hit = assertNotNull(ray.intersectTriangle(first, second, third))
        assertEquals(0.5, hit.parameter)
        val quarter = 0.25
        assertEquals(quarter, hit.firstWeight)
        assertEquals(quarter, hit.secondWeight)
        assertEquals(0.5, hit.thirdWeight)
        assertEquals(true, hit.frontFacing)
        assertEquals(hit, ray.intersectTriangle(first, second, third, maxParameter = 0.5, cullBackFaces = true))
        assertNull(ray.intersectTriangle(first, second, third, maxParameter = 0.49))

        val back = assertNotNull(ray.intersectTriangle(first, third, second))
        assertEquals(hit.parameter, back.parameter)
        assertEquals(hit.thirdWeight, back.secondWeight)
        assertEquals(false, back.frontFacing)
        assertNull(ray.intersectTriangle(first, third, second, cullBackFaces = true))
    }

    @Test
    fun sharedEdgesRemainClosed() {
        val first = Vector3F.ZERO
        val second = Vector3F(1f, 0f, 0f)
        val third = Vector3F(0f, 1f, 0f)
        val fourth = Vector3F(1f, 1f, 0f)
        val ray = Ray.of(Vector3F(0.25f, 0.75f, 2f), Vector3F(0f, 0f, -1f))
        val left = assertNotNull(ray.intersectTriangle(first, second, third))
        val right = assertNotNull(ray.intersectTriangle(second, fourth, third))
        assertEquals(left.parameter, right.parameter)
        assertEquals(0.0, left.firstWeight, absoluteTolerance = 0.0)
        assertEquals(0.0, right.secondWeight, absoluteTolerance = 0.0)
        assertNotNull(ray.withOrigin(second).intersectTriangle(first, second, third, maxParameter = 0.0))
        assertNull(ray.withOrigin(Vector3F(2f, 2f, 2f)).intersectTriangle(first, second, third))
    }

    @Test
    fun obliqueSharedEdge() {
        val first = Vector3F(1f, 1f, 1f)
        val second = Vector3F(3f, 2f, 1f)
        val third = Vector3F(1f, 2f, 3f)
        val fourth = Vector3F(3f, 3f, 3f)
        val ray = Ray.of(Vector3F(0f, -2f, 0f), Vector3F(1f, 2f, 1f))
        val left = assertNotNull(ray.intersectTriangle(first, second, third, cullBackFaces = true))
        val right = assertNotNull(ray.intersectTriangle(second, fourth, third, cullBackFaces = true))
        assertEquals(2.0, left.parameter)
        assertEquals(left.parameter, right.parameter)
        assertEquals(0.5, left.secondWeight)
        assertEquals(0.5, right.firstWeight)
        assertEquals(0.5, right.thirdWeight)
    }

    @Test
    fun worksAcrossAxesAndScales() {
        for (scale in listOf(Float.MIN_VALUE, 1f, Float.MAX_VALUE)) {
            val first = Vector3F.ZERO
            val second = Vector3F(0f, scale, 0f)
            val third = Vector3F(0f, 0f, scale)
            val ray = Ray.of(Vector3F(scale, 0f, 0f), Vector3F(-scale, 0f, 0f))
            val hit = assertNotNull(ray.intersectTriangle(first, second, third, cullBackFaces = true))
            assertEquals(1.0, hit.parameter)
            assertEquals(1.0, hit.firstWeight)
        }
    }

    @Test
    fun rejectsInvalidAndParallel() {
        val first = Vector3F.ZERO
        val second = Vector3F(1f, 0f, 0f)
        val third = Vector3F(0f, 1f, 0f)
        val ray = Ray.of(Vector3F(0.25f, 0.25f, 1f), Vector3F(0f, 0f, -1f))
        assertNull(ray.intersectTriangle(first, second, second))
        assertNull(ray.withDirection(Vector3F.RIGHT).intersectTriangle(first, second, third))
        assertNull(ray.withDirection(Vector3F.ZERO).intersectTriangle(first, second, third))
        assertNull(ray.withDirection(Vector3F(0f, 0f, 1f)).intersectTriangle(first, second, third))
        assertNull(ray.intersectTriangle(first, second, Vector3F(Float.NaN, 0f, 0f)))
        assertFailsWith<IllegalArgumentException> { ray.intersectTriangle(first, second, third, -1.0) }
    }
}
