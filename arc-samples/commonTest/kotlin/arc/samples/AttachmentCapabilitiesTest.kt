package arc.samples

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.TextureCapabilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

@Suppress("MagicNumber") // Probe sample limits on and between powers of two.
internal class AttachmentCapabilitiesTest {

    @Test
    fun roundsSampleLimitsDownWithoutRaisingTheRequest() {
        val request = Attachment(12, 9, depthStencil = false, samples = 8)
        for ((limit, expected) in listOf(1 to 1, 2 to 2, 3 to 2, 4 to 4, 6 to 4, 8 to 8, Int.MAX_VALUE to 8)) {
            val profile = TextureCapabilities(targets = true, maxSamples = limit)
            val result = request.supportedBy(profile)
            assertEquals(request.copy(samples = expected), result)
            assertEquals(expected == request.samples, profile.supports(request))
            assertTrue(profile.supports(result))
            assertSame(result, result.supportedBy(profile))
        }
        assertFailsWith<IllegalArgumentException> { request.copy(samples = 3) }
    }

    @Test
    fun choosesSamplesAfterNegotiatingTheFormatAndNumberOfOutputs() {
        val request = Attachment(128, 64, format = PixelFormat.RGBA16F, colors = 3, samples = 4)
        val profile = TextureCapabilities(targets = true, maxSamples = 6)
        assertEquals(Attachment(128, 64, samples = 4), request.supportedBy(profile))
        assertEquals(Attachment(128, 64, colors = 2), request.supportedBy(profile.copy(maxColors = 2)))
        assertEquals(request.copy(colors = 1, samples = 1), request.supportedBy(profile.copy(hdr = true)))
        assertEquals(request.copy(samples = 1), request.supportedBy(profile.copy(hdr = true, maxColors = 3)))
        assertFalse(profile.supports(request))
        assertFalse(profile.copy(hdr = true, maxColors = 3).supports(request))
    }

    @Test
    fun rejectsProfilesWithNoUsableTarget() {
        val request = Attachment(4, 4)
        val invalid = listOf(
            TextureCapabilities(),
            TextureCapabilities(targets = true, maxColors = 0),
            TextureCapabilities(targets = true, maxSamples = 0)
        )
        for (profile in invalid) {
            assertFalse(profile.supports(request))
            assertFailsWith<IllegalArgumentException> { request.supportedBy(profile) }
        }
    }
}
