package arc.util

import arc.ArcObjectProvider
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class SimpleColorTest {

    @BeforeTest
    fun installFactories() {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
    }

    @Test
    fun blendsAlphaInBothDirections() {
        val opaque = SimpleColor(0, 0, 0, 1.0)
        val transparent = SimpleColor(255, 255, 255, 0.0)
        val midpoint = SimpleColor(128, 128, 128, 0.5)

        assertEquals(opaque, opaque.interpolate(transparent, 0f))
        assertEquals(transparent, opaque.interpolate(transparent, 1f))
        assertEquals(midpoint, opaque.interpolate(transparent, 0.5f))
        assertEquals(midpoint, transparent.interpolate(opaque, 0.5f))
        assertEquals(opaque, opaque.interpolate(opaque, 0.5f))
        assertFailsWith<IllegalArgumentException> { opaque.interpolate(transparent, Float.NaN) }
    }

    @Test
    fun scalesAlphaBeforeClamping() {
        val color = SimpleColor(80, 120, 200, 0.25)

        assertEquals(SimpleColor(red = 160, green = 240, blue = 255, alpha = 0.5), color * 2.0)
        assertEquals(SimpleColor(red = 255, green = 255, blue = 255, alpha = 1.0), color * 8.0)
        assertEquals(SimpleColor(0, 0, 0, 0.0), color * -1.0)
    }
}
