package arc.font

/**
 * Untransformed bitmap-font line boxes in atlas pixels, not the bounds of nontransparent pixels.
 *
 * @property width Advance of the widest line, including supported trailing space glyphs.
 * @property height Number of lines times the font's line height, including blank lines.
 * @property lineCount Zero for empty text. Each LF, CR or CRLF starts one additional line.
 * @property glyphCount Number of supported, nonempty bitmap rectangles used to prepare the mesh.
 */
data class BitmapTextMetrics(val width: Long, val height: Long, val lineCount: Long, val glyphCount: Int)
