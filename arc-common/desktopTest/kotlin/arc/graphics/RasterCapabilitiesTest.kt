package arc.graphics

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RasterCapabilitiesTest {

    @Test
    fun combinedFlagEnablesBothModes() {
        val capabilities = RenderCapabilities(nonSolidFill = true)
        assertTrue(capabilities.linePolygonMode)
        assertTrue(capabilities.pointPolygonMode)
        for (mode in PolygonMode.entries) {
            capabilities.requireRaster(RasterState(polygonMode = mode))
        }
    }

    @Test
    fun lineOnlyRejectsPointMode() {
        val capabilities = RenderCapabilities(linePolygonMode = true)
        assertFalse(capabilities.nonSolidFill)
        capabilities.requireRaster(RasterState())
        capabilities.requireRaster(RasterState(polygonMode = PolygonMode.LINE))
        assertFailsWith<IllegalArgumentException> { capabilities.requireRaster(RasterState(polygonMode = PolygonMode.POINT)) }
    }

    @Test
    fun defaultOnlyAllowsFill() {
        val capabilities = RenderCapabilities()
        capabilities.requireRaster(RasterState())
        assertFailsWith<IllegalArgumentException> { capabilities.requireRaster(RasterState(polygonMode = PolygonMode.LINE)) }
        assertFailsWith<IllegalArgumentException> { capabilities.requireRaster(RasterState(polygonMode = PolygonMode.POINT)) }
    }
}
