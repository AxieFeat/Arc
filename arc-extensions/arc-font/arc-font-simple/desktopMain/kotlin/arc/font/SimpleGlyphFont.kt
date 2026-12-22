package arc.font

import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.texture.TextureAtlas
import com.ditchoom.buffer.DirectJvmBuffer
import korlibs.math.geom.Matrix4

internal class SimpleGlyphFont(
    override val drawer: Drawer,
    glyphs: List<Glyph>
) : GlyphFont {

    override val glyphs = glyphs.toList()
    private val layout = BitmapGlyphAtlas(this.glyphs)
    override val atlas: TextureAtlas = TextureAtlas.raw(DirectJvmBuffer(layout.pixels()), layout.width, layout.height)

    init {
        try {
            layout.cacheUvs(atlas)
        } catch (failure: Throwable) {
            atlas.cleanup()
            throw failure
        }
    }

    override fun prepare(matrix: Matrix4, text: String): VertexBuffer {
        var count = 0
        layout.forText(text) { count++ }
        val bytes = count.toLong() * VERTICES_PER_GLYPH * format.nextOffset
        require(bytes <= Int.MAX_VALUE) { "Text mesh is too large for a draw buffer" }
        val words = maxOf(1, (bytes / Float.SIZE_BYTES).toInt())
        return drawer.begin(DrawerMode.TRIANGLES, format, words).use { buffer ->
            var cursor = 0f
            layout.forText(text) { region ->
                val right = cursor + region.width
                val top = region.height.toFloat()
                buffer.addVertex(matrix, cursor, top, 0f).setTexture(region.u0, region.v1)
                buffer.addVertex(matrix, cursor, 0f, 0f).setTexture(region.u0, region.v0)
                buffer.addVertex(matrix, right, 0f, 0f).setTexture(region.u1, region.v0)

                buffer.addVertex(matrix, cursor, top, 0f).setTexture(region.u0, region.v1)
                buffer.addVertex(matrix, right, 0f, 0f).setTexture(region.u1, region.v0)
                buffer.addVertex(matrix, right, top, 0f).setTexture(region.u1, region.v1)
                cursor = right
            }
            buffer.build()
        }
    }

    override fun getGlyph(char: Char): Glyph? = layout[char]?.glyph
    override fun getGlyph(name: String): Glyph? = layout[name]?.glyph
    override fun getGlyph(codepoint: Int): Glyph? = layout[codepoint]?.glyph

    object Factory : GlyphFont.Factory {

        override fun create(drawer: Drawer, glyphs: List<Glyph>): GlyphFont = SimpleGlyphFont(drawer, glyphs)
    }

    private companion object {

        const val VERTICES_PER_GLYPH = 6

        val format = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.UV)
            .build()
    }
}
