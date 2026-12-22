package arc.graphics

import arc.ArcObjectProvider
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Quaternion
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

class KorlibsCameraTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun rollAndAssignedRotationAffectTheViewAndRay() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.rotate(0f, 0f, 90f)
        camera.update()

        assertEquals(1f, camera.view.v01, TOLERANCE)
        assertEquals(-1f, camera.view.v10, TOLERANCE)
        assertEquals(-1f, camera.ray.direction.z, TOLERANCE)

        camera.rotation = Quaternion.fromAxisAngle(Vector3F(0f, 1f, 0f), 90.degrees)
        camera.update()
        assertEquals(-1f, camera.ray.direction.x, TOLERANCE)

        // Roll about the new local Z must leave the externally assigned forward direction intact.
        camera.rotate(0f, 0f, 45f)
        camera.update()
        assertEquals(-1f, camera.ray.direction.x, TOLERANCE)

        camera.position = Vector3F(1f, 2f, 3f)
        camera.update()
        camera.reset()
        assertEquals(Vector3F(0f, 0f, -1f), camera.ray.direction)
        assertEquals(Vector3F(0f, 0f, 0f), camera.ray.origin)
    }

    @Test
    fun cachedMatricesFollowChangesAndRestoreTheCameraAfterManualOverrides() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.update()
        val projection = camera.projection
        val view = camera.view
        val combined = camera.combined
        val ray = camera.ray
        camera.updateAspect(0, 600)
        camera.update()
        assertSame(projection, camera.projection)
        assertSame(view, camera.view)
        assertSame(combined, camera.combined)
        assertSame(ray, camera.ray)

        camera.view = Matrix4()
        camera.projection = Matrix4()
        camera.update()
        assertSame(projection, camera.projection)
        assertSame(view, camera.view)

        camera.position = Vector3F(3f, 0f, 0f)
        camera.update()
        assertNotSame(view, camera.view)
        assertSame(projection, camera.projection)
        assertEquals(-3f, camera.view.v03)
        assertTrue(camera.frustum.isBoxInFrustum(3f, 0f, -1f, 3f, 0f, -1f))
        assertFalse(camera.frustum.isBoxInFrustum(0f, 0f, -1f, 0f, 0f, -1f))

        camera.updateAspect(600, 600)
        assertNotSame(projection, camera.projection)
    }

    private companion object {

        const val TOLERANCE = 0.00001f
    }
}
