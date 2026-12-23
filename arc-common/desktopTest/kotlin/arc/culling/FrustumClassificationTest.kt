package arc.culling

import arc.ArcObjectProvider
import arc.graphics.Camera
import arc.math.AABB
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FrustumClassificationTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun classifiesClosedClipVolume() {
        val frustum = Camera.of(60f, 800f, 600f).frustum
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(0f, 0f, 0f, 0f, 0f, 0f))
        frustum.update(Matrix4())
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(-1f, -1f, -1f, 1f, 1f, 1f))
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(1f, 0f, 0f, 1f, 0f, 0f))
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(0f, 0f, 0f, 2f, 2f, 2f))
        assertEquals(FrustumIntersection.OUTSIDE, frustum.classifyBox(2f, 0f, 0f, 3f, 1f, 1f))
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(AABB.of(Vector3F.ZERO, Vector3F.ONE)))
    }

    @Test
    fun supportsExplicitClipDepth() {
        val frustum = Camera.of(60f, 800f, 600f).frustum
        frustum.update(Matrix4(), ClipDepthRange.ZERO_TO_ONE)
        assertEquals(FrustumIntersection.OUTSIDE, frustum.classifyBox(0f, 0f, -1f, 0f, 0f, -0.5f))
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(0f, 0f, -1f, 0f, 0f, 0.5f))
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(0f, 0f, 0f, 0f, 0f, 1f))
        assertFalse(frustum.isBoxInFrustum(0f, 0f, -1f, 0f, 0f, -0.5f))
        frustum.update(Matrix4())
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(0f, 0f, -1f, 0f, 0f, -0.5f))
        assertTrue(frustum.isBoxInFrustum(0f, 0f, -1f, 0f, 0f, -0.5f))
    }

    @Test
    fun rejectsInvalidContainment() {
        val frustum = Camera.of(60f, 800f, 600f).frustum
        frustum.update(Matrix4())
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(1f, 0f, 0f, 0f, 1f, 1f))
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(Float.NaN, 0f, 0f, 1f, 1f, 1f))
        assertEquals(FrustumIntersection.OUTSIDE, frustum.classifyBox(Float.MAX_VALUE, 0f, 0f, Float.MAX_VALUE, 1f, 1f))
    }

    @Test
    fun respectsCameraTranslation() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.position = Vector3F(3f, 0f, 0f)
        camera.update()
        val frustum = camera.frustum
        assertEquals(FrustumIntersection.INSIDE, frustum.classifyBox(3f, 0f, -1f, 3f, 0f, -1f))
        assertEquals(FrustumIntersection.OUTSIDE, frustum.classifyBox(0f, 0f, -1f, 0f, 0f, -1f))
        assertTrue(frustum.isBoxInFrustum(3f, 0f, -1f, 3f, 0f, -1f))
        assertFalse(frustum.isBoxInFrustum(0f, 0f, -1f, 0f, 0f, -1f))
    }

    @Test
    fun preservesLegacyFrustumContract() {
        val frustum = object : Frustum {

            override fun isBoxInFrustum(aabb: AABB): Boolean = aabb.min.x >= 0f

            override fun isBoxInFrustum(
                minX: Float, minY: Float, minZ: Float,
                maxX: Float, maxY: Float, maxZ: Float
            ): Boolean = minX >= 0f

            override fun update(matrix: Matrix4) {
                // Legacy implementation exposes only binary visibility.
            }
        }
        assertEquals(FrustumIntersection.INTERSECTING, frustum.classifyBox(0f, 0f, 0f, 1f, 1f, 1f))
        assertEquals(FrustumIntersection.OUTSIDE, frustum.classifyBox(-1f, 0f, 0f, 1f, 1f, 1f))
        frustum.update(Matrix4(), ClipDepthRange.NEGATIVE_ONE_TO_ONE)
        assertFailsWith<UnsupportedOperationException> { frustum.update(Matrix4(), ClipDepthRange.ZERO_TO_ONE) }
    }
}
