package arc.audio

import korlibs.math.geom.Vector3F
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ListenerPoseTest {

    @Test
    fun acceptsOrthonormalFrames() {
        val pose = ListenerPose()
        assertEquals(Vector3F.ZERO, pose.position)
        assertEquals(Vector3F(0f, 0f, -1f), pose.forward)
        assertEquals(Vector3F(0f, 1f, 0f), pose.up)
        val right = Vector3F(1f, 0f, 0f)
        assertEquals(right, pose.copy(forward = right).forward)
    }

    @Test
    fun rejectsInvalidFrames() {
        for (invalid in listOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            assertFailsWith<IllegalArgumentException> { ListenerPose(position = Vector3F(invalid, 0f, 0f)) }
            assertFailsWith<IllegalArgumentException> { ListenerPose(forward = Vector3F(0f, invalid, -1f)) }
            assertFailsWith<IllegalArgumentException> { ListenerPose(up = Vector3F(0f, 1f, invalid)) }
        }
        assertFailsWith<IllegalArgumentException> { ListenerPose(forward = Vector3F.ZERO) }
        assertFailsWith<IllegalArgumentException> { ListenerPose(up = Vector3F(0f, 2f, 0f)) }
        assertFailsWith<IllegalArgumentException> { ListenerPose(up = Vector3F(0f, 0f, 1f)) }
        assertFailsWith<IllegalArgumentException> { ListenerPose(up = Vector3F(0f, 0.8f, 0.6f)) }
    }
}
