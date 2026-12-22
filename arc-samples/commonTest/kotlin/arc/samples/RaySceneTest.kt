package arc.samples

import arc.graphics.vertex.Mesh
import arc.raytracing.RayScene
import arc.raytracing.RayTracingGeometry
import korlibs.math.geom.Matrix4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Matrix and visibility test vectors.
class RaySceneTest {

    @Test
    fun rejectsInvalidTransforms() {
        val scene = Scene()
        val geometry = Geometry()
        val invalid = listOf(
            Matrix4.scale(1f, 0f, 1f),
            Matrix4.translation(Float.NaN, 0f, 0f),
            Matrix4.scale(1f, 1f, 1f, 2f)
        )
        for (transform in invalid) {
            assertFailsWith<IllegalArgumentException> { scene.add(geometry, transform, 1, 255) }
        }
        assertTrue(scene.instances.isEmpty())

        val instance = scene.add(geometry, Matrix4.scale(-1f, 2f, 3f), 1, 255)
        scene.update()
        for (transform in invalid) {
            assertFailsWith<IllegalArgumentException> { instance.transform = transform }
        }
        assertEquals(Matrix4.scale(-1f, 2f, 3f), instance.transform)
        scene.checkBuilt()
        instance.transform = Matrix4.translation(4f, 5f, 6f)
        assertFailsWith<IllegalStateException> { scene.checkBuilt() }
        scene.update()
        assertEquals(listOf(false, true), scene.builds)
    }

    @Test
    fun ownsInstanceMembership() {
        val scene = Scene()
        val view = scene.instances
        val instance = scene.add(Geometry(), Matrix4.IDENTITY, 1, 255)
        scene.build()
        val iterator = view.iterator()
        assertEquals(instance, iterator.next())
        assertFailsWith<NoSuchElementException> { iterator.next() }
        if (iterator is MutableIterator<*>) assertFailsWith<UnsupportedOperationException> { iterator.remove() }
        if (view is MutableCollection<*>) assertFailsWith<UnsupportedOperationException> { view.clear() }
        assertEquals(1, view.size)
        scene.checkBuilt()
        scene.remove(instance)
        assertTrue(view.isEmpty())
        scene.update()
        assertEquals(listOf(false, false), scene.builds)
    }

    private class Geometry : RayTracingGeometry {

        override val mesh: Mesh get() = error("No native geometry is needed")
        override fun rebuild(topologyChanged: Boolean) = Unit
        override fun close() = Unit
    }

    private class Scene : RayScene(4) {

        val builds = mutableListOf<Boolean>()
        override fun revision(geometry: RayTracingGeometry) = 1L
        override fun record(refit: Boolean) {
            builds.add(refit)
        }
        override fun destroy() = Unit
    }
}
