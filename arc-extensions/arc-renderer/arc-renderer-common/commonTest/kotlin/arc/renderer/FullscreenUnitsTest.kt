package arc.renderer

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame

class FullscreenUnitsTest {

    @Test
    fun prefixesMatchDeclaredUnits() {
        for (size in 0..32) {
            val prefix = fullscreenTextureUnits(size)
            assertEquals(size, prefix.size)
            assertEquals((0 until size).toSet(), prefix)
            assertEquals((0 until size).toList(), prefix.toList())
            assertFalse(-1 in prefix)
            assertFalse(size in prefix)
        }
    }

    @Test
    fun commonPrefixesAreShared() {
        for (size in 0..16) {
            assertSame(fullscreenTextureUnits(size), fullscreenTextureUnits(size))
        }
        for (unit in 0 until 16) {
            assertSame(fullscreenSourceUniform(unit), fullscreenSourceUniform(unit))
            assertEquals("source$unit", fullscreenSourceUniform(unit))
        }
        assertEquals("source32", fullscreenSourceUniform(32))
    }
}
