package arc.raytracing.vk

import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

@Suppress("MagicNumber") // Explicit native build capacities and geometry counts.
class AccelerationPlanTest {

    @Test
    fun refitsMatchingGeometry() {
        assertTrue(canRefitAcceleration(true, accelerationGeometryKey(6, 10), accelerationGeometryKey(6, 10), 512, 512))
        assertTrue(canRefitAcceleration(true, accelerationGeometryKey(0, 0), accelerationGeometryKey(0, 0), 512, 256))
    }

    @Test
    fun rebuildsWhenStorageMustGrow() {
        assertFalse(canRefitAcceleration(true, accelerationGeometryKey(6, 10), accelerationGeometryKey(6, 10), 512, 513))
        assertFalse(canRefitAcceleration(true, accelerationGeometryKey(6, 10), accelerationGeometryKey(6, 10), 0, 256))
    }

    @Test
    fun packsBothGeometryLimits() {
        assertNotEquals(accelerationGeometryKey(0, 1), accelerationGeometryKey(1, 0))
        assertNotEquals(accelerationGeometryKey(Int.MAX_VALUE, 0), accelerationGeometryKey(Int.MAX_VALUE, Int.MAX_VALUE))
    }

    @Test
    fun rebuildsChangedGeometryLimits() {
        assertFalse(canRefitAcceleration(true, accelerationGeometryKey(6, 10), accelerationGeometryKey(6, 11), 512, 512))
        assertFalse(canRefitAcceleration(true, accelerationGeometryKey(6, 10), accelerationGeometryKey(7, 10), 512, 512))
        assertFalse(canRefitAcceleration(true, accelerationGeometryKey(-1, -1), accelerationGeometryKey(0, 0), 512, 512))
        assertFalse(canRefitAcceleration(false, accelerationGeometryKey(6, 10), accelerationGeometryKey(6, 10), 512, 512))
    }
}
