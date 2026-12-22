package arc.graphics

import arc.ArcObjectProvider
import arc.culling.ClipDepthRange
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import korlibs.math.geom.Vector4F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScreenRayProjectorTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun followsTranslatedRotatedCamera() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.position = Vector3F(2f, 3f, 4f)
        camera.rotate(pitch = 15f, yaw = 32f, roll = 8f)
        camera.update()

        val center = assertNotNull(camera.screenRay(400f, 300f))
        val expected = camera.position + camera.ray.direction * camera.zNear
        assertTrue(expected.isAlmostEquals(center.origin, TOLERANCE))
        assertTrue(camera.ray.direction.isAlmostEquals(center.direction, TOLERANCE))
        val projector = assertNotNull(camera.screenRays())
        val topLeft = assertNotNull(projector.rayAt(0f, 0f))
        val clip = camera.combined.transform(Vector4F(topLeft.origin, 1f))
        assertEquals(-1f, clip.x / clip.w, TOLERANCE)
        assertEquals(1f, clip.y / clip.w, TOLERANCE)
        assertEquals(-1f, clip.z / clip.w, TOLERANCE)
        assertEquals(1f, topLeft.direction.length, TOLERANCE)
        camera.position = Vector3F.ZERO
        camera.update()
        assertEquals(topLeft, projector.rayAt(0f, 0f))
    }

    @Test
    fun acceptsExplicitClipConventions() {
        val ordinary = assertNotNull(ScreenRayProjector.create(Matrix4(), 100f, 100f))
        val zero = assertNotNull(ScreenRayProjector.create(Matrix4(), 100f, 100f, ClipDepthRange.ZERO_TO_ONE))
        val reversed = assertNotNull(ScreenRayProjector.create(Matrix4(), 100f, 100f, reversedDepth = true))
        val center = 50f
        val usualRay = assertNotNull(ordinary.rayAt(center, center))
        assertEquals(Vector3F(0f, 0f, -1f), usualRay.origin)
        assertEquals(Vector3F(0f, 0f, 1f), usualRay.direction)
        assertEquals(Vector3F.ZERO, assertNotNull(zero.rayAt(center, center)).origin)
        assertEquals(Vector3F(0f, 0f, -1f), assertNotNull(reversed.rayAt(center, center)).direction)
    }

    @Test
    fun rejectsUndefinedProjection() {
        assertNull(ScreenRayProjector.create(Matrix4(), width = 0f, height = 100f))
        assertNull(ScreenRayProjector.create(Matrix4(), width = 100f, height = Float.NaN))
        assertNull(ScreenRayProjector.create(Matrix4() * 0f, width = 100f, height = 100f))
        assertNull(ScreenRayProjector.create(Matrix4() * Float.NaN, width = 100f, height = 100f))
        val valid = assertNotNull(ScreenRayProjector.create(Matrix4(), 100f, 100f))
        assertNull(valid.rayAt(Float.NaN, 0f))
        assertNotNull(valid.rayAt(-1f, 2f))
    }

    private companion object {

        const val TOLERANCE = 0.0001f
    }
}
