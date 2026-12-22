package arc.samples

import arc.input.CameraActions
import korlibs.math.geom.Vector2F
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class PortableSceneTest {

    @Test
    fun sharedVertexStream() {
        val control = PortableScene(false)
        val forest = PortableScene(true)
        assertContentEquals(ControlFrame(0).texture(), control.pixels)
        assertContentEquals(control.vertices, forest.vertices)
        val draws = mutableListOf<List<Int>>()
        for (scene in listOf(control, forest)) {
            scene.draw { first, count, instances, constants ->
                draws += listOf(first, count, instances, constants.last().toInt())
            }
        }
        assertEquals(listOf(listOf(0, 9, 1, 0), listOf(6, 3, 10_000, 2), listOf(6, 3, 10_000, 1)), draws)
    }

    @Test
    fun backgroundDeltaIsBounded() {
        val scene = PortableScene(true)
        val right = CameraActions(Vector2F(1f, 0f), Vector2F(0f, 0f), false)
        scene.step(right, 0.0)
        assertEquals(0f, scene.parameters[0])
        scene.step(right, 42.0)
        assertEquals(0.1f, scene.parameters[0])
    }
}
