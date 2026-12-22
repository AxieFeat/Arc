package arc.font

import arc.texture.TextureAtlas
import java.nio.ByteBuffer

/** CPU layout and lookup tables for one bitmap font. Texture storage is created separately. */
internal class BitmapGlyphAtlas(glyphs: List<Glyph>) {

    private val entries = glyphs.map(::Region)
    private val characters: BitmapGlyphIndex<Region>
    private val codepoints: BitmapGlyphIndex<Region>
    private val ascii: Array<Region?>
    private val names = mutableMapOf<String, Region>()

    private val packing: BitmapGlyphPacking
    val width: Int get() = packing.width
    val height: Int get() = packing.height
    val lineHeight: Int

    init {
        var widest = 1
        var tallest = 0
        var totalArea = 0L
        for (region in entries) {
            require(region.width <= BitmapGlyphPacking.MAX_SIDE && region.height <= BitmapGlyphPacking.MAX_SIDE) {
                "Glyph '${region.glyph.name}' exceeds the bitmap atlas limit"
            }
            totalArea += region.width.toLong() * region.height
            widest = maxOf(widest, region.width)
            if (region.width > 0) tallest = maxOf(tallest, region.height)
            // Preserve the original first-match behavior when a font contains aliases.
            names.putIfAbsent(region.glyph.name, region)
        }
        lineHeight = tallest
        require(totalArea <= BitmapGlyphPacking.MAX_SIDE.toLong() * BitmapGlyphPacking.MAX_SIDE) { "Glyph area exceeds the bitmap atlas limit" }
        packing = BitmapGlyphPacking.place(entries, widest)

        characters = BitmapGlyphIndex(entries) { it.glyph.char.code }
        codepoints = BitmapGlyphIndex(entries) { it.glyph.codepoint }
        // Fixed small fast path for HUD labels; the combined lookup keeps character-before-codepoint precedence.
        val asciiCount = if (entries.isEmpty()) 0 else ASCII_COUNT
        ascii = Array(asciiCount) { code -> characters[code] ?: codepoints[code] }
    }

    operator fun get(char: Char): Region? = characters[char.code]
    operator fun get(name: String): Region? = names[name]
    operator fun get(codepoint: Int): Region? = codepoints[codepoint]

    inline fun layoutText(text: String, place: (Region, Long, Long) -> Unit): BitmapTextMetrics {
        return layoutBitmapText(
            text,
            lineHeight,
            { codepoint -> textRegion(codepoint) },
            { region -> if (region.height == 0) 0 else region.width },
            place
        )
    }

    private fun textRegion(codepoint: Int): Region? {
        if (codepoint < ascii.size) return ascii[codepoint]
        val byChar = if (codepoint <= Char.MAX_VALUE.code) characters[codepoint] else null
        return byChar ?: codepoints[codepoint]
    }

    /** Writes opaque white pixels into a single, zero-initialized RGBA upload buffer; the position stays at zero. */
    fun pixels(): ByteBuffer {
        val pixels = ByteBuffer.allocateDirect(width * height * Int.SIZE_BYTES)
        for (region in entries) {
            for ((rowIndex, row) in region.glyph.pattern.withIndex()) {
                val start = (region.y + rowIndex) * width + region.x
                for ((column, filled) in row.withIndex()) {
                    if (filled) pixels.putInt((start + column) * Int.SIZE_BYTES, -1)
                }
            }
        }
        return pixels
    }

    fun cacheUvs(atlas: TextureAtlas) {
        for (region in entries) {
            if (region.width == 0 || region.height == 0) continue
            val min = atlas.uv(region.x, region.y)
            val max = atlas.uv(region.x + region.width, region.y + region.height)
            // If a capped atlas cannot fit a guard on an axis, confine its filter footprint to this bitmap.
            val insetU = if (packing.gapX == 0) (max.first - min.first) * 0.5f / region.width else 0f
            val insetV = if (packing.gapY == 0) (max.second - min.second) * 0.5f / region.height else 0f
            region.u0 = min.first + insetU
            region.v1 = min.second + insetV
            region.u1 = max.first - insetU
            region.v0 = max.second - insetV
        }
    }

    class Region(val glyph: Glyph) {

        val width = glyph.width
        val height = glyph.height
        var x = 0
        var y = 0
        var u0 = 0f
        var v0 = 0f
        var u1 = 0f
        var v1 = 0f
    }

    private companion object {

        const val ASCII_COUNT = 128
    }
}
