package arc.model

import arc.ArcObjectProvider
import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.SimpleModelTexture
import korlibs.math.geom.Vector3F
import kotlin.random.Random
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Exercise fractional coordinates, negative axes and exact epsilon boundaries.
class IndexedCullingTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelFactories.bootstrap(ArcObjectProvider)
    }

    @Test
    fun matchesScalarAcrossAxes() {
        val random = Random(62)
        val boxes = List(480) { index ->
            val start = Vector3F(random.nextInt(-3, 10) * 0.25f, random.nextInt(-4, 8) * 0.125f, random.nextInt(-5, 6) * 0.5f)
            val extent = Vector3F(random.nextInt(4) * 0.25f, random.nextInt(4) * 0.125f, random.nextInt(3) * 0.5f)
            val rotation = if (index % 11 == 0) Vector3F(0f, 90f, 0f) else Vector3F.ZERO
            box(start, start + extent, rotation)
        }
        compareAll(boxes)
    }

    @Test
    fun keepsEpsilonAndCoverage() {
        val source = box(Vector3F(-1f, 0f, 0f), Vector3F(0f, 1f, 1f))
        val inside = box(Vector3F(FACE_EPSILON, -0.5f, -2f), Vector3F(1f, 1.5f, 2f))
        val outside = box(Vector3F(Float.fromBits(FACE_EPSILON.toBits() + 1), -0.5f, -2f), Vector3F(2f, 2f, 3f))
        val filler = List(64) { index -> box(Vector3F(index + 5.25f, 0f, 0f), Vector3F(index + 5.625f, 1f, 1f)) }
        val inclusive = compareAll(filler + listOf(source, inside))
        assertTrue(inclusive.covers(source, Face.EAST))
        assertFalse(inclusive.covers(inside, Face.WEST))
        assertFalse(compareAll(filler + listOf(source, outside)).covers(source, Face.EAST))
    }

    @Test
    fun fallsBackOnMalformedBounds() {
        val cubes = List(48) { index -> box(Vector3F(index.toFloat(), 0f, 0f), Vector3F(index + 1f, 1f, 1f)) }
        for (invalid in listOf(Float.NaN, Float.POSITIVE_INFINITY, 3f)) {
            val malformed = object : Cube by cubes.first() {
                override val from = Vector3F(invalid, 0f, 0f)
            }
            val model = SimpleModel(cubes.drop(1).map { it.copy() } + malformed, texture = SimpleModelTexture())
            assertNull(FaceCoverageIndex.create(model.cubes))
            val expected = model.cubes.map { source -> source.faces.keys.filterNot { model.hasNearFace(source, it) }.toSet() }
            model.cullFaces()
            assertEquals(expected, model.cubes.map { it.faces.keys })
        }
        assertNull(FaceCoverageIndex.create(cubes.take(2)))
    }

    @Test
    fun rebuildsAfterTranslations() {
        val boxes = List(64) { index -> box(Vector3F(index * 2f, 0f, 0f), Vector3F(index * 2f + 1f, 1f, 1f)) }
        val model = SimpleModel(boxes, texture = SimpleModelTexture())
        model.cullFaces()
        assertTrue(Face.EAST in boxes[0].faces && Face.WEST in boxes[1].faces)
        boxes[1].translate(-1f, 0f, 0f)
        model.cullFaces()
        assertFalse(Face.EAST in boxes[0].faces || Face.WEST in boxes[1].faces)
    }

    private fun compareAll(cubes: List<Cube>): FaceCoverageIndex {
        val index = assertNotNull(FaceCoverageIndex.create(cubes))
        val reference = SimpleModel(cubes, texture = SimpleModelTexture())
        for (cube in cubes) {
            for (face in Face.entries) {
                assertEquals(reference.hasNearFace(cube, face), index.covers(cube, face), "Face $face of ${cube.uuid}")
            }
        }
        return index
    }

    private fun box(from: Vector3F, to: Vector3F, rotation: Vector3F = Vector3F.ZERO) = SimpleCube(
        from = from, to = to, rotation = rotation, faces = Face.entries.associateWithTo(mutableMapOf<Face, CubeFace>()) { SimpleCubeFace() }
    )
}
