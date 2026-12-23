package arc.samples

import arc.graphics.FeaturePolicy
import arc.graphics.GeometryCapabilities
import arc.graphics.RenderCapabilities
import arc.graphics.TextureCapabilities
import arc.lighting.LightingRequest
import arc.lighting.LightingTechnique
import arc.lighting.select
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Literal test vectors make the expected values explicit.
class LightingPlanTest {

    private val caps = RenderCapabilities(
        compute = true,
        maxStorageBuffers = 2,
        maxStorageBufferRange = 1_000_000,
        maxTextureUnits = 4,
        geometry = GeometryCapabilities(maxBufferSize = 1_000_000),
        textures = TextureCapabilities(targets = true, depthSampling = true, hdr = true, maxColors = 3)
    )

    @Test
    fun budgetAndFallback() {
        val request = LightingRequest(budget = 0)
        val fallback = request.select(caps, 193, 113, 2000)
        assertEquals(LightingTechnique.FORWARD, fallback.technique)
        assertEquals(0L, fallback.bytes)
        assertTrue("budget" in fallback.reason)
        val required = request.copy(policy = FeaturePolicy.REQUIRED)
        val failure = assertFailsWith<IllegalArgumentException> { required.select(caps, 193, 113, 2000) }
        assertTrue("budget" in failure.message.orEmpty())
        assertEquals(LightingTechnique.FORWARD_PLUS, request.copy(budget = 350_000).select(caps, 193, 113, 2000).technique)
        assertEquals(LightingTechnique.CLUSTERED, LightingRequest().select(caps, 193, 113, 2000).technique)
        assertEquals(LightingTechnique.FORWARD, LightingRequest().select(caps, 193, 113, 3).technique)
    }

    @Test
    fun rejectsMissingFeatures() {
        val noCompute = caps.copy(compute = false)
        val required = LightingRequest(LightingTechnique.FORWARD_PLUS, FeaturePolicy.REQUIRED)
        assertFailsWith<IllegalArgumentException> { required.select(noCompute, 16, 16, 10) }
        val off = required.copy(policy = FeaturePolicy.DISABLED)
        assertEquals(0L, off.select(caps, 16, 16, 10).bytes)

        val deferred = LightingRequest(LightingTechnique.DEFERRED)
        val limited = caps.copy(textures = caps.textures.copy(maxColors = 2))
        assertEquals(0L, deferred.select(limited, 16, 16, 1).bytes)
        assertEquals(16L * 16 * 28, deferred.select(caps, 16, 16, 1).bytes)
    }
}
