package arc.model

import arc.ArcObjectProvider
import arc.model.cube.CubeFace
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.group.SimpleElementGroup
import arc.model.texture.SimpleModelTexture
import korlibs.math.geom.Vector3F
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModelCullingTest {

    @BeforeTest
    fun bootstrap() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        SimpleModelFactories.bootstrap(ArcObjectProvider)
    }

    @Test
    fun keepsMovingSectionSeams() {
        val fixed = cube(0)
        val arm = cube(1)
        val elbow = cube(2)
        val hand = cube(3)
        val model = SimpleModel(
            listOf(fixed, arm, elbow, hand),
            listOf(group("limb", arm, elbow), group("hand", hand)),
            texture = SimpleModelTexture()
        )

        assertTrue(model.hasNearFace(fixed, Face.EAST))
        model.cullFaces()

        assertTrue(Face.EAST in fixed.faces)
        assertTrue(Face.WEST in arm.faces)
        assertFalse(Face.EAST in arm.faces)
        assertFalse(Face.WEST in elbow.faces)
        assertTrue(Face.EAST in elbow.faces)
        assertTrue(Face.WEST in hand.faces)
    }

    @Test
    fun keepsMultiplyOwnedFaces() {
        val left = cube(0)
        val shared = cube(1)
        val right = cube(2)
        val model = SimpleModel(
            listOf(left, shared, right),
            listOf(group("part", left, shared), group("part", shared, right)),
            texture = SimpleModelTexture()
        )
        model.cullFaces()
        assertTrue(Face.EAST in left.faces && Face.WEST in shared.faces)
        assertTrue(Face.EAST in shared.faces && Face.WEST in right.faces)
    }

    @Test
    fun cullsUnassignedNeighbors() {
        val left = cube(0)
        val right = cube(1)
        val face = cube(3)
        val model = SimpleModel(
            listOf(left, right, face), listOf(group("moving", face)), texture = SimpleModelTexture()
        )
        model.cullFaces()
        assertFalse(Face.EAST in left.faces)
        assertFalse(Face.WEST in right.faces)
    }

    @Test
    fun customProviderKeepsSeams() {
        val left = cube(0)
        val right = cube(1)
        val mixed = SimpleModel(listOf(left, right), listOf(group("limb", right)), texture = SimpleModelTexture())
        val custom = object : Model by mixed {
            override fun cullFaces() {
                super<Model>.cullFaces()
            }
        }
        custom.cullFaces()
        assertTrue(Face.EAST in left.faces && Face.WEST in right.faces)
    }

    private fun cube(x: Int) = SimpleCube(
        from = Vector3F(x.toFloat(), 0f, 0f),
        to = Vector3F(x + 1f, 1f, 1f),
        faces = Face.entries.associateWithTo(mutableMapOf<Face, CubeFace>()) { SimpleCubeFace() }
    )

    private fun group(name: String, vararg cubes: SimpleCube) = SimpleElementGroup(name, cubes.map { it.uuid }.toSet())
}
