package arc.font

import arc.annotations.InternalApi

/** Scan the same integer line boxes for measurement and mesh generation, without allocating per-character positions. */
@InternalApi
inline fun <T : Any> layoutBitmapText(
    text: String,
    lineHeight: Int,
    lookup: (Int) -> T?,
    advance: (T) -> Int,
    place: (T, Long, Long) -> Unit
): BitmapTextMetrics {
    var cursor = 0L
    var widest = 0L
    var lines = if (text.isEmpty()) 0L else 1L
    var baseline = 0L
    var glyphs = 0
    var index = 0
    while (index < text.length) {
        val char = text[index++]
        if (char == '\r' || char == '\n') {
            if (char == '\r' && index < text.length && text[index] == '\n') index++
            widest = maxOf(widest, cursor)
            cursor = 0
            lines++
            baseline -= lineHeight
        } else {
            val paired = char.isHighSurrogate() && index < text.length && text[index].isLowSurrogate()
            val codepoint = if (paired) bitmapCodepoint(char, text[index++]) else char.code
            val glyph = lookup(codepoint) ?: continue
            val pixels = advance(glyph)
            if (pixels > 0) {
                place(glyph, cursor, baseline)
                cursor += pixels
                glyphs++
            }
        }
    }
    return BitmapTextMetrics(maxOf(widest, cursor), lines * lineHeight, lines, glyphs)
}

@PublishedApi
internal fun bitmapCodepoint(high: Char, low: Char): Int {
    val block = Char.MAX_LOW_SURROGATE - Char.MIN_LOW_SURROGATE + 1
    return Char.MAX_VALUE.code + 1 + (high - Char.MIN_HIGH_SURROGATE) * block + (low - Char.MIN_LOW_SURROGATE)
}
