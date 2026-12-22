package arc.samples

import arc.ArcObjectProvider
import arc.input.CameraActions
import korlibs.math.geom.Vector2F
import korlibs.math.geom.Vector3F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class CameraSceneTest {

    @Test
    fun recordsAndReplaysCameraActions() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()

        val scene = CameraScene(800, 600)
        val frames = CameraScenario.record(scene)
        val camera = scene.camera
        val zero = Vector2F(0f, 0f)
        val forward = Vector2F(0f, 1f)

        assertEquals(12, frames.size)
        assertEquals(
            listOf(forward, forward, Vector2F(-1f, 0f), Vector2F(0f, -1f), Vector2F(1f, 0f)),
            frames.take(5).map { it.actions.move }
        )
        assertTrue(frames.drop(5).all { it.actions.move == zero })
        assertEquals(Vector2F(20f, -8f), frames[7].actions.look)
        assertTrue(frames.filterIndexed { index, _ -> index != 7 }.all { it.actions.look == zero })
        assertFalse(frames[8].actions.captured)
        assertTrue(frames.drop(9).all { it.actions.captured })

        val position = camera.position
        val direction = camera.ray.direction
        assertEquals(Vector3F(0f, 0f, 2.75f), position)
        assertEquals(0.087103f, direction.x, 0.00001f)
        assertEquals(0.034899f, direction.y, 0.00001f)
        assertEquals(-0.995588f, direction.z, 0.00001f)

        val decoded = CameraRecording.decode(CameraRecording.encode(frames))
        assertEquals(frames, decoded)
        scene.replay(decoded)
        assertEquals(position, camera.position)
        assertEquals(direction, camera.ray.direction)
    }

    @Test
    fun resolvesRelativeGroundMotion() {
        val actions = CameraActions(Vector2F(1f, 1f), Vector2F(0f, 0f), true)
        val direction = Vector3F(1f, 2f, 0f)
        val diagonal = actions.horizontal(direction)
        assertEquals(1f, diagonal.lengthSquared, 0.00001f)
        assertTrue(diagonal.x > 0f && diagonal.z > 0f && diagonal.y == 0f)

        val analog = actions.copy(move = Vector2F(0f, 0.5f))
        assertEquals(Vector3F(0.5f, 0f, 0f), analog.horizontal(direction))
        assertEquals(Vector3F(0f, 0f, 0f), analog.horizontal(Vector3F(0f, 1f, 0f)))
    }

    @Test
    fun rejectsInvalidRecordings() {
        assertFailsWith<IllegalArgumentException> { CameraRecording.decode("arc-camera-v2") }
        val invalid = listOf("0 1", "-1 0 1 0 0 true", "1 NaN 0 0 0 true", "1 0 0 0 Infinity true", "1 0 1 0 0 yes")
        for (frame in invalid) {
            assertFailsWith<IllegalArgumentException> { CameraRecording.decode("arc-camera-v1\n$frame") }
        }
    }
}
