package arc.raytracing.vk

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Explicit native build capacities and geometry counts.
class AccelerationPlanTest {

    @Test
    fun refitsMatchingGeometry() {
        assertTrue(canRefitAcceleration(true, true, 6, 6, 10, 10, 512, 512))
        assertTrue(canRefitAcceleration(true, true, 0, 0, 0, 0, 512, 256))
    }

    @Test
    fun rebuildsWhenStorageMustGrow() {
        assertFalse(canRefitAcceleration(true, true, 6, 6, 10, 10, 512, 513))
        assertFalse(canRefitAcceleration(true, true, 6, 6, 10, 10, 0, 256))
    }

    @Test
    fun rebuildsChangedGeometryLimits() {
        assertFalse(canRefitAcceleration(true, true, 6, 6, 10, 11, 512, 512))
        assertFalse(canRefitAcceleration(true, true, 6, 7, 10, 10, 512, 512))
        assertFalse(canRefitAcceleration(true, true, -1, 0, -1, 0, 512, 512))
        assertFalse(canRefitAcceleration(false, true, 6, 6, 10, 10, 512, 512))
        assertFalse(canRefitAcceleration(true, false, 6, 6, 10, 10, 512, 512))
    }
}
