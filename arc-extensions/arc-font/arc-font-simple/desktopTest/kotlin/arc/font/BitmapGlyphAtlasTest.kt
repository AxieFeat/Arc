package arc.font

import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class BitmapGlyphAtlasTest {

    private fun rectangle(char: Char, width: Int, height: Int): Glyph =
        Glyph(char, char.toString(), char.code, Collections.nCopies(height, Collections.nCopies(width, true)))

    @Test
    fun keepsThinAndRaggedEdges() {
        val ribbonWidth = 257
        val ribbon = rectangle('W', ribbonWidth, 1)
        val atlas = BitmapGlyphAtlas(listOf(ribbon))
        assertEquals(ribbonWidth + 1, atlas.width)
        assertEquals(2, atlas.height)
        val ribbonPixels = atlas.pixels()
        assertTrue(ribbonPixels.isDirect)
        assertEquals(0, ribbonPixels.position())
        assertEquals(-1, ribbonPixels.getInt((ribbonWidth - 1) * Int.SIZE_BYTES))
        assertEquals(0, ribbonPixels.getInt(ribbonWidth * Int.SIZE_BYTES))
        assertEquals(0, ribbonPixels.getInt(atlas.width * Int.SIZE_BYTES))

        val ragged = Glyph('R', pattern = listOf(listOf(true), listOf(false, true, true)))
        val rows = BitmapGlyphAtlas(listOf(ragged))
        val data = rows.pixels()
        assertEquals(3, ragged.width)
        assertEquals(0, data.getInt(Int.SIZE_BYTES))
        assertEquals(-1, data.getInt((rows.width + 2) * Int.SIZE_BYTES))
    }

    @Test
    fun packsWithoutOverlap() {
        val glyphs = listOf(rectangle('A', 5, 4), rectangle('B', 5, 4), rectangle('C', 5, 4))
        val atlas = BitmapGlyphAtlas(glyphs)
        val occupied = mutableSetOf<Int>()
        val pixels = atlas.pixels()

        for (glyph in glyphs) {
            val region = checkNotNull(atlas[glyph.char])
            for (row in 0 until region.height) {
                for (column in 0 until region.width) {
                    val x = region.x + column
                    val y = region.y + row
                    assertTrue(x in 0 until atlas.width && y in 0 until atlas.height)
                    assertTrue(occupied.add(y * atlas.width + x))
                    assertEquals(-1, pixels.getInt((y * atlas.width + x) * Int.SIZE_BYTES))
                }
            }
        }
        assertEquals(glyphs.sumOf { it.width * it.height }, occupied.size)
        assertEquals(glyphs.sumOf { (it.width + 1) * (it.height + 1) }, atlas.width * atlas.height)
    }

    @Test
    fun resolvesAliasesAndCodepoints() {
        val first = rectangle('A', 1, 1)
        val alias = first.copy(pattern = listOf(listOf(false)))
        val earth = 0x1F30D
        val emoji = first.copy(char = '\u0000', name = "earth", codepoint = earth)
        val atlas = BitmapGlyphAtlas(listOf(first, alias, emoji, Glyph()))
        val visited = mutableListOf<String>()

        assertSame(first, atlas['A']?.glyph)
        assertSame(first, atlas["A"]?.glyph)
        assertSame(first, atlas['A'.code]?.glyph)
        assertSame(emoji, atlas[earth]?.glyph)
        assertNull(atlas["unknown"])
        atlas.layoutText("A🌍🌙 A\uD800A") { region, _, _ -> visited += region.glyph.name }
        assertEquals(listOf("A", "earth", "A", "A"), visited)
    }

    @Test
    fun handlesEmptyAndOversizeFonts() {
        val atlas = BitmapGlyphAtlas(listOf(Glyph(), Glyph(pattern = listOf(emptyList()))))
        assertEquals(0, Glyph().width)
        assertEquals(1, atlas.width)
        assertEquals(1, atlas.height)
        assertEquals(0, atlas.pixels().getInt(0))
        val maxDimension = 8192
        assertFailsWith<IllegalArgumentException> { BitmapGlyphAtlas(listOf(rectangle('X', maxDimension + 1, 1))) }

        val full = rectangle('X', maxDimension, maxDimension)
        assertFailsWith<IllegalArgumentException> { BitmapGlyphAtlas(listOf(full, full)) }
    }
}
