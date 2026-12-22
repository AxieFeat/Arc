package arc.device

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame
import kotlin.test.assertTrue

class OshiDeviceTest {

    @Test
    fun startupDoesNotProbeHardware() {
        val blocked = IllegalStateException("No hardware telemetry")
        var probes = 0
        val device = object : OshiDevice({
            probes++
            throw blocked
        }) {
            override fun findUsedGpu(): GPU? = null
        }

        assertTrue(device.java.isNotBlank())
        assertEquals(0, probes)
        assertSame(blocked, assertFailsWith<IllegalStateException> { device.motherBoard })
        assertEquals(1, probes)
    }

    @Test
    fun reportsMissingHardwareNames() {
        val device = object : OshiDevice({ throw IllegalStateException("No CPU telemetry") }) {
            override fun findUsedGpu(): GPU = throw NoClassDefFoundError("No native GPU probe")
        }
        assertEquals("CPU | GPU: [unavailable (IllegalStateException) | unavailable (NoClassDefFoundError)]", device.describeHardware())
    }

    @Test
    fun diagnosticsPropagateErrors() {
        val failure = AssertionError("Unexpected probe failure")
        val device = object : OshiDevice({ throw failure }) {
            override fun findUsedGpu(): GPU? = null
        }
        assertSame(failure, assertFailsWith<AssertionError> { device.describeHardware() })
    }
}
