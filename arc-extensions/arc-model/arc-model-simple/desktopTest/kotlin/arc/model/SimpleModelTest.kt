package arc.model

import arc.ArcObjectProvider
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.SimpleModelTexture
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SimpleModelTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun translatedBoundsTrackCorners() {
        val cube = SimpleCube(to = Vector3F(2f, 4f, 6f))
        val old = cube.aabb

        cube.translate(1f, -2f, 0f)

        assertEquals(Vector3F(0f, 0f, 0f), old.min)
        assertEquals(cube.from, cube.aabb.min)
        assertEquals(cube.to, cube.aabb.max)
        assertEquals(Vector3F(2f, 0f, 3f), cube.aabb.center)
    }

    @Test
    fun onlyCullFullyCoveredFaces() {
        val cube = SimpleCube(to = Vector3F(1f, 1f, 1f))
        val small = SimpleCube(from = Vector3F(1f, 0f, 0f), to = Vector3F(2f, 0.5f, 1f))
        val rotated = small.copy(to = Vector3F(2f, 1f, 1f), rotation = Vector3F(0f, 0f, 1f))
        val model = SimpleModel(listOf(cube, small, rotated), texture = SimpleModelTexture())

        assertFalse(model.hasNearFace(cube, Face.EAST))
        assertTrue(model.hasNearFace(small, Face.WEST))
        assertFalse(model.hasNearFace(rotated, Face.WEST))
    }

    @Test
    fun builderKeepsSnapshot() {
        val builder = SimpleModel.Builder()
        assertFailsWith<IllegalStateException> { builder.build() }

        val model = builder.setTexture(SimpleModelTexture()).build()
        val geometry = SimpleCube.Builder()
        val cube = geometry.build()

        builder.addCube(cube)
        geometry.addFace(Face.SOUTH, SimpleCubeFace())

        assertTrue(model.cubes.isEmpty())
        assertTrue(cube.faces.isEmpty())
        assertEquals(1, builder.build().cubes.size)
        assertEquals(setOf(Face.SOUTH), geometry.build().faces.keys)
    }
}
