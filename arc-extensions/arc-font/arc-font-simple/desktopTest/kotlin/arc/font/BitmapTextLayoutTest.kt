package arc.font

import kotlin.test.Test
import kotlin.test.assertEquals

class BitmapTextLayoutTest {

    private val first = Glyph('A', "A", 'A'.code, List(2) { List(3) { true } })
    private val second = Glyph('B', "B", 'B'.code, List(5) { listOf(true) })
    private val space = Glyph(' ', "space", ' '.code, listOf(listOf(false, false)))
    private val earth = first.copy(char = '\u0000', name = "earth", codepoint = 0x1F30D)
    private val atlas = BitmapGlyphAtlas(listOf(first, second, space, earth, Glyph()))

    @Test
    fun measuresAndPlacesMixedLines() {
        val positions = mutableListOf<Pair<Long, Long>>()
        val metrics = atlas.layoutText("A \r\nB\n\r🌍") { _, left, baseline -> positions += left to baseline }
        val row = second.height.toLong()
        val firstLineWidth = first.width.toLong() + space.width
        assertEquals(second.height, atlas.lineHeight)
        assertEquals(listOf(0L to 0L, 3L to 0L, 0L to -row, 0L to -3 * row), positions)
        assertEquals(BitmapTextMetrics(firstLineWidth, 4 * row, 4, 4), metrics)
    }

    @Test
    fun distinguishesEmptyAndBlank() {
        val row = second.height.toLong()
        val padded = first.width.toLong() + 2 * space.width
        fun measure(text: String) = atlas.layoutText(text) { _, _, _ -> }
        assertEquals(BitmapTextMetrics(0, 0, 0, 0), measure(""))
        assertEquals(BitmapTextMetrics(0, 2 * row, 2, 0), measure("\r\n"))
        assertEquals(BitmapTextMetrics(0, 3 * row, 3, 0), measure("\n\r"))
        assertEquals(BitmapTextMetrics(padded, 2 * row, 2, 3), measure("A  \n"))
        assertEquals(BitmapTextMetrics(3, row, 1, 1), measure("\uD800🌙A"))
        assertEquals(BitmapTextMetrics(0, row, 1, 0), measure("Z"))
        assertEquals(BitmapTextMetrics(0, 0, 2, 0), BitmapGlyphAtlas(emptyList()).layoutText("\n") { _, _, _ -> })
    }
}
