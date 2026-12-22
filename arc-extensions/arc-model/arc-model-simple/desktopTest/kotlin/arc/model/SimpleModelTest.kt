package arc.model

import arc.ArcObjectProvider
import arc.model.cube.CubeFace
import arc.model.cube.FaceUvRotation
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.SimpleModelTexture
import korlibs.math.geom.Vector2I
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SimpleModelTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelFactories.bootstrap(ArcObjectProvider)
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
    fun normalizesFaceTextureAngles() {
        val builder = CubeFace.builder()
        val maximumQuarterTurns = 16
        for (quarter in -maximumQuarterTurns..maximumQuarterTurns) {
            val expected = FaceUvRotation.entries[quarter.mod(4)]
            val authored = quarter * 90f
            assertEquals(expected, FaceUvRotation.fromDegrees(authored))
            assertEquals(expected.degrees.toFloat(), builder.rotation(authored).build().rotation)
        }
        builder.rotation(FaceUvRotation.CLOCKWISE_90)
        val halfQuarter = 45f
        val belowQuarter = 89.99f
        for (invalid in listOf(halfQuarter, belowQuarter, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { builder.rotation(invalid) }
            assertEquals(90f, builder.build().rotation)
        }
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
    fun sharesAndOverridesFaces() {
        val texture = SimpleModelTexture()
        val built = model(texture) {
            cube {
                setTo(1f, 1f, 1f)
                faces { setUvMax(16, 16) }
                faces(Face.NORTH, Face.EAST) {
                    setUvMin(4, 8)
                    setCull(false)
                }
            }
        }

        val sides = built.cubes.single().faces
        assertSame(texture, built.texture)
        assertEquals(Face.entries.toSet(), sides.keys)
        assertSame(sides[Face.UP], sides[Face.DOWN])
        assertSame(sides[Face.NORTH], sides[Face.EAST])
        assertEquals(Vector2I(16, 16), sides.getValue(Face.UP).uvMax)
        assertEquals(Vector2I(4, 8), sides.getValue(Face.EAST).uvMin)
        assertTrue(sides.getValue(Face.UP).isCullable)
        assertFalse(sides.getValue(Face.NORTH).isCullable)
    }

    @Test
    fun cullingHonorsFaceOptOut() {
        val built = model(SimpleModelTexture()) {
            cube {
                setTo(1f, 1f, 1f)
                faces(Face.EAST) { setCull(false) }
            }
            cube {
                setFrom(1f, 0f, 0f)
                setTo(2f, 1f, 1f)
                faces(Face.WEST) {}
            }
        }

        built.cullFaces()
        assertTrue(Face.EAST in built.cubes[0].faces)
        assertTrue(built.cubes[1].faces.isEmpty())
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
