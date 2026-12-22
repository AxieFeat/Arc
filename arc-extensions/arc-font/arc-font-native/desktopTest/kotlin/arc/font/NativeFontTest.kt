package arc.font

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty

/** Requires a user-selected TrueType/OpenType font with Latin and Arabic coverage. */
@EnabledIfSystemProperty(named = "arc.font.testFile", matches = ".+")
@Suppress("MagicNumber") // Literal font sizes make the test vectors explicit.
class NativeFontTest {

    private val source get() = Files.readAllBytes(Path.of(System.getProperty("arc.font.testFile")))

    @Test
    fun shapesMonotoneUnicodeClusters() {
        NativeFontProvider.of().use { provider ->
            val face = provider.load("test", source)
            val latin = "office A\u0301 \uD83D\uDE00"
            val arabic = "السَّلَامُ عليكم"
            val ltr = face.shape(latin, 24f)
            val rtl = face.shape(arabic, 24f, FontDirection.RTL, "ar")
            assertFalse(ltr.glyphs.isEmpty())
            assertFalse(rtl.glyphs.isEmpty())
            assertClusters(ltr)
            assertClusters(rtl)
            assertTrue(ltr.glyphs.any { it.clusterEnd - it.clusterStart > 1 })
            assertEquals(ltr.glyphs, face.shape(latin, 24f).glyphs)
            assertEquals(rtl.glyphs, face.shape(arabic, 24f, FontDirection.RTL, "ar").glyphs)
            assertTrue(face.shape("", 24f).glyphs.isEmpty())
            assertEquals(ltr.glyphs, face.shape(latin, 24f).glyphs)
        }
    }

    @Test
    fun rasterizesAndRejectsClosedFace() {
        val provider = NativeFontProvider.of()
        val face = provider.load("test", source)
        try {
            assertTrue(face.contains('A'.code))
            val glyph = face.shape("A", 32f).glyphs.single()
            val one = face.rasterize(glyph.glyphId, 32f)
            val two = face.rasterize(glyph.glyphId, 32f)
            assertTrue(one.width > 0 && one.height > 0 && one.alpha.any { it.toInt() != 0 })
            assertArrayEquals(one.alpha, two.alpha)
            assertEquals(0, face.rasterize(face.shape(" ", 32f).glyphs.single().glyphId, 32f).alpha.size)
        } finally {
            provider.cleanup()
        }
        provider.cleanup()
        assertThrows(IllegalStateException::class.java) { face.shape("A", 32f) }
    }

    private fun assertClusters(run: ShapedRun) {
        val starts = run.glyphs.map { it.clusterStart }
        val ordered = if (run.direction == FontDirection.LTR) starts.sorted() else starts.sortedDescending()
        assertEquals(ordered, starts)
        val logical = starts.distinct().sorted()
        for (glyph in run.glyphs) {
            assertTrue(glyph.clusterStart in run.text.indices)
            val next = logical.firstOrNull { it > glyph.clusterStart } ?: run.text.length
            assertEquals(next, glyph.clusterEnd)
        }
    }
}
