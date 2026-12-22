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
    private val atlasLayout = BitmapGlyphAtlas(this.glyphs)
    override val lineHeight: Int get() = atlasLayout.lineHeight
    override val atlas: TextureAtlas = TextureAtlas.raw(DirectJvmBuffer(atlasLayout.pixels()), atlasLayout.width, atlasLayout.height)

    init {
        try {
            atlasLayout.cacheUvs(atlas)
        } catch (failure: Throwable) {
            atlas.cleanup()
            throw failure
        }
    }

    override fun prepare(matrix: Matrix4, text: String): VertexBuffer {
        val count = measure(text).glyphCount
        val bytes = count.toLong() * VERTICES_PER_GLYPH * format.nextOffset
        require(bytes <= Int.MAX_VALUE) { "Text mesh is too large for a draw buffer" }
        val words = maxOf(1, (bytes / Float.SIZE_BYTES).toInt())
        return drawer.begin(DrawerMode.TRIANGLES, format, words).use { buffer ->
            atlasLayout.layoutText(text) { region, cursor, baseline ->
                val left = cursor.toFloat()
                val right = (cursor + region.width).toFloat()
                val bottom = baseline.toFloat()
                val top = (baseline + region.height).toFloat()
                buffer.addVertex(matrix, left, top, 0f).setTexture(region.u0, region.v1)
                buffer.addVertex(matrix, left, bottom, 0f).setTexture(region.u0, region.v0)
                buffer.addVertex(matrix, right, bottom, 0f).setTexture(region.u1, region.v0)

                buffer.addVertex(matrix, left, top, 0f).setTexture(region.u0, region.v1)
                buffer.addVertex(matrix, right, bottom, 0f).setTexture(region.u1, region.v0)
                buffer.addVertex(matrix, right, top, 0f).setTexture(region.u1, region.v1)
            }
            buffer.build()
        }
    }

    override fun measure(text: String): BitmapTextMetrics = atlasLayout.layoutText(text) { _, _, _ -> }

    override fun getGlyph(char: Char): Glyph? = atlasLayout[char]?.glyph
    override fun getGlyph(name: String): Glyph? = atlasLayout[name]?.glyph
    override fun getGlyph(codepoint: Int): Glyph? = atlasLayout[codepoint]?.glyph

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
