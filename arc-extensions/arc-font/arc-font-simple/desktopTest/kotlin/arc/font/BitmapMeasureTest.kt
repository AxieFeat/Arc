package arc.font

import arc.graphics.Drawer
import arc.graphics.vertex.VertexBuffer
import arc.texture.TextureAtlas
import korlibs.math.geom.Matrix4
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals

class BitmapMeasureTest {

    @Test
    fun measuresWithoutRenderObjects() {
        val face = Glyph('A', "first", 'A'.code, listOf(listOf(true)))
        val duplicate = face.copy(name = "later", pattern = listOf(listOf(true, true)))
        val earth = Glyph('\u0000', "earth", 0x1F30D, List(3) { List(4) { true } })
        val byCode = Glyph('!', "fallback", 'B'.code, listOf(listOf(true, true)))
        val glyphs = listOf(face, duplicate, earth, byCode)
        val font = CpuBitmapFont(glyphs)
        assertEquals(3, font.lineHeight)
        val expected = BitmapTextMetrics(5, 9, 3, 3)
        assertEquals(expected, font.measure("A🌍\r\nB\r"))
        assertEquals(expected, BitmapGlyphAtlas(glyphs).layoutText("A🌍\r\nB\r") { _, _, _ -> })
    }

    @Test
    fun retainsWideLogicalAdvances() {
        // A virtual row has a large logical width without allocating a bitmap or a graphics buffer.
        val wide = Glyph('W', pattern = listOf(Collections.nCopies(Int.MAX_VALUE, true)))
        assertEquals(BitmapTextMetrics(2L * Int.MAX_VALUE, 1, 1, 2), CpuBitmapFont(listOf(wide)).measure("WW"))
    }

    private class CpuBitmapFont(override val glyphs: List<Glyph>) : GlyphFont {

        override val drawer: Drawer get() = error("Measuring must not request a drawer")
        override val atlas: TextureAtlas get() = error("Measuring must not request an atlas")

        override fun getGlyph(char: Char): Glyph? = glyphs.firstOrNull { it.char == char }

        override fun getGlyph(name: String): Glyph? = glyphs.firstOrNull { it.name == name }

        override fun getGlyph(codepoint: Int): Glyph? = glyphs.firstOrNull { it.codepoint == codepoint }

        override fun prepare(matrix: Matrix4, text: String): VertexBuffer = error("Measuring must not prepare a mesh")
    }
}
