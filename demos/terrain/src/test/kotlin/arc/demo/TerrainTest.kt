package arc.demo

import arc.demo.entity.VoxelCollision
import arc.demo.screen.RaycastHit
import arc.demo.screen.pickBlock
import arc.model.Face
import korlibs.math.geom.Vector3F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TerrainTest {

    @Test
    fun startsInNegativeCell() {
        val origin = Vector3F(-0.2f, 1f, 0.1f)
        val ray = Vector3F(-1f, 0f, 0f)
        val hit = pickBlock(origin, ray, 1f) { x, _, _ -> x == -2 }

        assertEquals(RaycastHit(-2, 1, 0, Face.EAST), hit)
        assertNull(pickBlock(origin, ray, 0.7f) { x, _, _ -> x == -2 })
    }

    @Test
    fun selectsOppositeFace() {
        val origin = Vector3F(0.5f, 0.5f, 0.5f)

        for (face in Face.entries) {
            val hit = pickBlock(origin, face.normal * -1f, 1f) { x, y, z -> x != 0 || y != 0 || z != 0 }
            assertEquals(face, hit?.face)
        }
    }

    @Test
    fun restsOnFloorAndSlides() {
        val collision = VoxelCollision { x, y, _ -> y < 0 || x == -2 }
        val origin = Vector3F(-0.2f, 0f, 0.5f)
        val position = collision.move(origin, Vector3F(-0.4f, -0.5f, 0.1f))

        assertEquals(-0.4f, position.x, 0.001f)
        assertEquals(0f, position.y)
        assertEquals(0.6f, position.z, 0.001f)
    }
}
