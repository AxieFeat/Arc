package arc.font

/**
 * This class represents some glyph in glyph-based fonts.
 *
 * @param char The symbol this glyph represents.
 * @param name Name of this glyph.
 * @param codepoint Glyph ordinal number.
 * @param pattern Rows of bitmap pixels. Missing pixels in shorter rows are transparent.
 */
data class Glyph(
    val char: Char = ' ',
    val name: String = "",
    val codepoint: Int = 0,
    val pattern: List<List<Boolean>> = emptyList()
) {

    /**
     * Width of the widest row in pixels, or zero for an empty bitmap.
     */
    val width: Int
        get() = pattern.maxOfOrNull { it.size } ?: 0

    /**
     * Height of this glyph.
     */
    val height: Int
        get() = pattern.size
}
