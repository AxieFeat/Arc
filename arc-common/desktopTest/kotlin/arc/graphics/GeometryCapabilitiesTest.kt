package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GeometryCapabilitiesTest {

    @Test
    fun defaultsRemainConservative() {
        val limits = GeometryCapabilities()
        assertEquals(1, limits.minVertexStrideAlignment)
        assertFalse(limits.triangleFans)
    }

    @Test
    fun immediateBackendsSupportFans() {
        val limits = ImmediateGraphicsDevice.limits(16, baseVertex = true)
        assertEquals(1, limits.minVertexStrideAlignment)
        assertTrue(limits.triangleFans)
    }
}
