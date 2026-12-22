package arc.graphics

import arc.ArcObjectProvider
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Quaternion
import korlibs.math.geom.Vector3F
import korlibs.math.geom.degrees
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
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
    fun rollUpdatesViewAndRay() {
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
        camera.rotate(0f, 0f, roll = 45f)
        camera.update()
        assertEquals(-1f, camera.ray.direction.x, TOLERANCE)

        camera.position = Vector3F(1f, 2f, 3f)
        camera.update()
        camera.reset()
        assertEquals(Vector3F(0f, 0f, -1f), camera.ray.direction)
        assertEquals(Vector3F(0f, 0f, 0f), camera.ray.origin)
    }

    @Test
    fun invalidationRestoresMatrices() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.update()
        val projection = camera.projection
        val view = camera.view
        val combined = camera.combined
        val ray = camera.ray
        camera.updateAspect(width = 0, height = 600)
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

        camera.updateAspect(width = 600, height = 600)
        assertNotSame(projection, camera.projection)
    }

    @Test
    fun invalidLensKeepsPublishedState() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.update()
        val projection = camera.projection
        val combined = camera.combined
        val ray = camera.ray
        val fov = camera.fov
        val near = camera.zNear
        val far = camera.zFar
        camera.fov = Float.NaN
        assertFailsWith<IllegalArgumentException> { camera.update() }
        assertSame(projection, camera.projection)
        assertSame(combined, camera.combined)
        assertSame(ray, camera.ray)

        camera.fov = fov
        camera.zNear = 0f
        assertFailsWith<IllegalArgumentException> { camera.update() }
        camera.zNear = near
        camera.zFar = camera.zNear
        assertFailsWith<IllegalArgumentException> { camera.update() }
        camera.zFar = far
        camera.update()
        assertSame(projection, camera.projection)
        assertSame(combined, camera.combined)
    }

    @Test
    fun rejectsInvalidPose() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.update()
        val rotation = camera.rotation
        val view = camera.view
        val ray = camera.ray
        assertFailsWith<IllegalArgumentException> { camera.rotate(0f, Float.NaN, 0f) }
        assertEquals(rotation, camera.rotation)
        camera.position = Vector3F(Float.POSITIVE_INFINITY, 0f, 0f)
        assertFailsWith<IllegalArgumentException> { camera.update() }
        assertSame(view, camera.view)
        assertSame(ray, camera.ray)
        camera.position = Vector3F.ZERO
        camera.update()
        assertSame(view, camera.view)
        assertSame(ray, camera.ray)
    }

    @Test
    fun rejectsOverflowingMatrices() {
        val camera = Camera.of(60f, 800f, 600f)
        camera.update()
        val combined = camera.combined
        val projection = camera.projection
        val view = camera.view
        camera.position = Vector3F(Float.MAX_VALUE, Float.MAX_VALUE, Float.MAX_VALUE)
        assertFailsWith<IllegalArgumentException> { camera.update() }
        assertSame(combined, camera.combined)
        assertSame(view, camera.view)
        assertSame(projection, camera.projection)
        camera.position = Vector3F.ZERO
        camera.update()
        assertSame(combined, camera.combined)
    }

    private companion object {

        const val TOLERANCE = 0.00001f
    }
}
