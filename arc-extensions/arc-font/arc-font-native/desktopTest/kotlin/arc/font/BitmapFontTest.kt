package arc.font

import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.condition.EnabledIfSystemProperty

/** Requires a bitmap-only emoji font such as Noto Color Emoji. */
@EnabledIfSystemProperty(named = "arc.font.bitmapTestFile", matches = ".+")
@Suppress("MagicNumber") // Explicit test sizes and the Unicode grinning face.
class BitmapFontTest {

    @Test
    fun scalesFixedStrikeGlyphs() {
        val bytes = Files.readAllBytes(Path.of(System.getProperty("arc.font.bitmapTestFile")))
        NativeFontProvider.of().use { provider ->
            val face = provider.load("emoji", bytes)
            assertTrue(face.contains(0x1f600))
            val emoji = "\uD83D\uDE00"
            val small = face.shape(emoji, 24f).glyphs.single()
            val large = face.shape(emoji, 48f).glyphs.single()
            assertEquals(small.glyphId, large.glyphId)
            assertEquals(2, large.clusterEnd)
            assertTrue(small.advanceX > 0f)
            assertEquals(small.advanceX * 2f, large.advanceX, 0.1f)
            val one = face.rasterize(small.glyphId, 24f)
            val two = face.rasterize(small.glyphId, 24f, 2f)
            assertTrue(one.width in 1..48 && one.height in 1..48)
            assertTrue(two.width in one.width * 2 - 1..one.width * 2 + 1)
            assertTrue(two.height in one.height * 2 - 1..one.height * 2 + 1)
            assertTrue(one.alpha.any { it.toUByte().toInt() > 0 })
            assertTrue(two.alpha.any { it.toUByte().toInt() > 0 })
            assertEquals(small, face.shape(emoji, 24f).glyphs.single())
        }
    }
}
