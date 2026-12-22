package arc.font

import arc.texture.TextureAtlas
import java.util.Collections
import kotlin.math.floor
import kotlin.test.Test
import kotlin.test.assertEquals

/** Independent level-zero bilinear REPEAT sampling, with each original bitmap transparent outside its own rectangle. */
class BitmapGlyphSamplingTest {

    @Test
    fun isolatesBilinearFootprints() {
        val blank = rectangle(' ', 3, 2, false)
        val ink = rectangle('X', 3, 4)
        val ragged = Glyph('R', pattern = listOf(listOf(true), listOf(false, true, true)))
        val dot = rectangle('.', 1, 1)
        val glyphs = listOf(blank, ink, ragged, dot)
        val layout = BitmapGlyphAtlas(glyphs)
        layout.cacheUvs(TextureSize(layout.width, layout.height))
        val data = layout.pixels()
        for (glyph in glyphs) {
            val region = checkNotNull(layout[glyph.char])
            for (row in 0 until glyph.height * SCALE) {
                val y = (row + 0.5) / SCALE
                val v = region.v1 + (region.v0 - region.v1) * (y / glyph.height)
                for (column in 0 until glyph.width * SCALE) {
                    val x = (column + 0.5) / SCALE
                    val u = region.u0 + (region.u1 - region.u0) * (x / glyph.width)
                    val expected = bilinear(x - 0.5, y - 0.5) { cx, cy ->
                        if (glyph.pattern.getOrNull(cy)?.getOrNull(cx) == true) 1 else 0
                    }
                    val actual = bilinear(u * layout.width - 0.5, v * layout.height - 0.5) { cx, cy ->
                        val index = cy.mod(layout.height) * layout.width + cx.mod(layout.width)
                        if (data.getInt(index * Int.SIZE_BYTES) != 0) 1 else 0
                    }
                    assertEquals(expected, actual, UV_TOLERANCE, "Glyph ${glyph.char}, pixel ($column,$row)")
                }
            }
        }
    }

    @Test
    fun trimsLargeSparseEnvelopes() {
        val side = 4096
        val large = BitmapGlyphAtlas(listOf(rectangle('A', side, side)))
        assertEquals(side + 1, large.width)
        assertEquals(side + 1, large.height)
        assertEquals(side, large.lineHeight)
    }

    @Test
    fun retainsMaximumSizedGlyphs() {
        val limit = 8192
        val halfTexel = 0.5f / limit
        val wide = BitmapGlyphAtlas(listOf(rectangle('W', limit, 1), rectangle('.', 1, 1)))
        assertEquals(limit, wide.width)
        wide.cacheUvs(TextureSize(wide.width, wide.height))
        val ribbon = checkNotNull(wide['W'])
        assertEquals(halfTexel, ribbon.u0)
        assertEquals(1f - halfTexel, ribbon.u1)
        assertEquals(ribbon.y.toFloat() / wide.height, ribbon.v1)
        assertEquals((ribbon.y + 1f) / wide.height, ribbon.v0)
        val single = checkNotNull(wide['.'])
        assertEquals(single.u0, single.u1)

        val full = BitmapGlyphAtlas(listOf(rectangle('F', limit, limit)))
        assertEquals(limit, full.width)
        assertEquals(limit, full.height)
        full.cacheUvs(TextureSize(full.width, full.height))
        val all = checkNotNull(full['F'])
        assertEquals(halfTexel, all.u0)
        assertEquals(halfTexel, all.v1)
        assertEquals(1f - halfTexel, all.u1)
        assertEquals(1f - halfTexel, all.v0)
    }

    @Test
    fun fitsCrowdedOldAtlases() {
        val tileSide = 4096
        val tiles = ('A'..'D').map { rectangle(it, tileSide, tileSide) }
        val crowded = BitmapGlyphAtlas(tiles)
        assertEquals(2 * tileSide, crowded.width)
        assertEquals(2 * tileSide, crowded.height)
        crowded.cacheUvs(TextureSize(crowded.width, crowded.height))
        for (glyph in tiles) {
            val region = checkNotNull(crowded[glyph.char])
            assertEquals((region.x + 0.5f) / crowded.width, region.u0)
            assertEquals((region.x + region.width - 0.5f) / crowded.width, region.u1)
            assertEquals((region.y + 0.5f) / crowded.height, region.v1)
            assertEquals((region.y + region.height - 0.5f) / crowded.height, region.v0)
        }
    }

    private fun rectangle(char: Char, width: Int, height: Int, filled: Boolean = true): Glyph {
        return Glyph(char, pattern = Collections.nCopies(height, Collections.nCopies(width, filled)))
    }

    private inline fun bilinear(x: Double, y: Double, at: (Int, Int) -> Int): Double {
        val left = floor(x).toInt()
        val top = floor(y).toInt()
        val dx = x - left
        val dy = y - top
        return (1 - dy) * ((1 - dx) * at(left, top) + dx * at(left + 1, top)) +
                dy * ((1 - dx) * at(left, top + 1) + dx * at(left + 1, top + 1))
    }

    private class TextureSize(override val width: Int, override val height: Int) : TextureAtlas {

        override fun bind() = error("Sampling layout must not bind a texture")
        override fun unbind() = error("Sampling layout must not unbind a texture")
        override fun cleanup() = error("Sampling layout must not destroy a texture")
    }

    private companion object {

        const val SCALE = 5
        const val UV_TOLERANCE = 0.00001
    }
}
