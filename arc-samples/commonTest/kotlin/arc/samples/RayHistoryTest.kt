package arc.samples

import arc.graphics.FeaturePolicy
import arc.graphics.RenderCapabilities
import arc.raytracing.RayHistory
import arc.raytracing.RayMode
import arc.raytracing.RayRequest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class RayHistoryTest {

    @Test
    fun capabilitiesAndBudgets() {
        val device = RenderCapabilities(rayQuery = true, accelerationStructures = true, maxStorageBufferRange = 1_000_000)
        val query = RayRequest(RayMode.QUERY)
        assertEquals(RayMode.QUERY, query.select(device, 64, 64).mode)
        assertEquals(RayMode.RASTER, query.copy(budget = 0).select(device, 64, 64).mode)
        assertEquals(RayMode.RASTER, query.copy(policy = FeaturePolicy.DISABLED).select(device, 64, 64).mode)
        val required = RayRequest(RayMode.PIPELINE, FeaturePolicy.REQUIRED)
        val failure = assertFailsWith<IllegalArgumentException> { required.select(device, 64, 64) }
        assertTrue("pipeline" in failure.message.orEmpty())
        assertFailsWith<IllegalArgumentException> { FeaturePolicy.resolve(FeaturePolicy.AUTO, FeaturePolicy.REQUIRED, false) }
    }

    @Test
    fun budgetOnResize() {
        val device = RenderCapabilities(rayQuery = true, maxStorageBufferRange = Long.MAX_VALUE)
        val query = RayRequest(RayMode.QUERY, budget = 128L * 96 * 68)
        assertEquals(query.budget, query.select(device, 128, 96).bytes)
        assertEquals("History exceeds budget", query.select(device, 151, 96).reason)
        assertEquals("History exceeds texture dimensions", query.select(device.copy(maxTextureDimension = 96), 128, 96).reason)
        assertEquals("History exceeds storage range", query.select(device.copy(maxStorageBufferRange = 128L * 96 * 64 - 1), 128, 96).reason)
        assertFailsWith<IllegalArgumentException> { query.copy(policy = FeaturePolicy.REQUIRED).select(device, 151, 96) }
    }

    @Test
    fun invalidateHistory() {
        val history = RayHistory()
        val key = RayHistory.Key(1, 320, 180, 0)
        history.begin(key)
        history.commit(1)
        assertEquals(1, history.begin(key))
        history.commit(63)
        assertEquals(64, history.begin(key))
        assertFailsWith<IllegalArgumentException> { history.begin(key.copy(scale = Float.POSITIVE_INFINITY)) }
        assertEquals(64, history.begin(key))
        for (next in listOf(key.copy(generation = 2), key.copy(width = 321), key.copy(revision = 1), key.copy(scale = 2f))) {
            assertEquals(0, history.begin(next))
            history.commit(1)
        }
        assertEquals(0, history.begin(key, cut = true))
        assertFailsWith<IllegalArgumentException> { history.commit(0) }
    }
}
