package arc.font

import arc.texture.TextureAtlas
import java.nio.ByteBuffer
import kotlin.math.abs

/** CPU layout and lookup tables for one bitmap font. Texture storage is created separately. */
internal class BitmapGlyphAtlas(glyphs: List<Glyph>) {

    private val entries = glyphs.map(::Region)
    private val characters: BitmapGlyphIndex<Region>
    private val codepoints: BitmapGlyphIndex<Region>
    private val ascii: Array<Region?>
    private val names = mutableMapOf<String, Region>()

    val width: Int
    val height: Int
    val lineHeight: Int

    init {
        var widest = 1
        var tallest = 0
        var totalArea = 0L
        for (region in entries) {
            require(region.width <= MAX_SIDE && region.height <= MAX_SIDE) { "Glyph '${region.glyph.name}' exceeds the bitmap atlas limit" }
            totalArea += region.width.toLong() * region.height
            widest = maxOf(widest, region.width)
            if (region.width > 0) tallest = maxOf(tallest, region.height)
            // Preserve the original first-match behavior when a font contains aliases.
            names.putIfAbsent(region.glyph.name, region)
        }
        lineHeight = tallest
        require(totalArea <= MAX_SIDE.toLong() * MAX_SIDE) { "Glyph area exceeds the bitmap atlas limit" }

        val sorted = entries.sortedByDescending { it.height }
        var bestWidth = 0
        var bestHeight = 0
        var bestArea = Int.MAX_VALUE
        var candidate = powerOfTwo(widest)
        while (candidate <= MAX_SIDE) {
            val used = pack(sorted, candidate, place = false)
            if (used <= MAX_SIDE) {
                val rows = powerOfTwo(used)
                val area = candidate * rows
                if (area < bestArea || area == bestArea && abs(candidate - rows) < abs(bestWidth - bestHeight)) {
                    bestWidth = candidate
                    bestHeight = rows
                    bestArea = area
                }
            }
            candidate *= 2
        }
        require(bestWidth > 0) { "The glyphs do not fit a ${MAX_SIDE}x$MAX_SIDE shelf atlas" }
        width = bestWidth
        height = bestHeight
        pack(sorted, width, place = true)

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
            region.u0 = min.first
            region.v1 = min.second
            region.u1 = max.first
            region.v0 = max.second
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

        const val MAX_SIDE = 8192
        const val ASCII_COUNT = 128

        fun powerOfTwo(value: Int): Int = if (value <= 1) 1 else Integer.highestOneBit(value - 1) * 2

        /** Height-sorted shelves: measure first, record coordinates only for the chosen width. */
        fun pack(sorted: List<Region>, width: Int, place: Boolean): Int {
            var x = 0
            var y = 0
            var shelfHeight = 0
            for (region in sorted) {
                if (region.width == 0 || region.height == 0) continue
                if (x + region.width > width) {
                    x = 0
                    y += shelfHeight
                    shelfHeight = 0
                }
                if (y + region.height > MAX_SIDE) return MAX_SIDE + 1
                if (place) {
                    region.x = x
                    region.y = y
                }
                x += region.width
                shelfHeight = maxOf(shelfHeight, region.height)
            }
            return y + shelfHeight
        }
    }
}
