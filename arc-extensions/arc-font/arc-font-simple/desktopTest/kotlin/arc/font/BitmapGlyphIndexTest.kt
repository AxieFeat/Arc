package arc.font

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class BitmapGlyphIndexTest {

    @Test
    fun keepsDenseAliasesAndHoles() {
        val entries = listOf(Entry(2), Entry(3), Entry(2), Entry(5))
        val index = BitmapGlyphIndex(entries, Entry::key)
        assertSame(entries.first(), index[2])
        assertSame(entries.last(), index[entries.last().key])
        assertNull(index[1])
        assertNull(index[4])
        assertNull(index[entries.last().key + 1])
        assertNull(BitmapGlyphIndex(emptyList<Entry>(), Entry::key)[0])
    }

    @Test
    fun keepsSparseAliasesAndBounds() {
        val random = Random(42)
        val entries = buildList {
            add(Entry(Int.MAX_VALUE))
            add(Entry(Int.MIN_VALUE))
            repeat(512) { add(Entry(random.nextInt(-128, 128))) }
            add(Entry(Int.MAX_VALUE))
            add(Entry(Int.MIN_VALUE))
        }
        val index = BitmapGlyphIndex(entries, Entry::key)
        val radius = 256
        for (key in -radius..radius) {
            assertSame(entries.firstOrNull { it.key == key }, index[key])
        }
        assertSame(entries[0], index[Int.MAX_VALUE])
        assertSame(entries[1], index[Int.MIN_VALUE])
        assertNull(index[Int.MAX_VALUE - 1])
        assertNull(index[Int.MIN_VALUE + 1])
    }

    @Test
    fun keepsTextAliasPrecedence() {
        val bitmap = listOf(listOf(true))
        val alias = Glyph('X', "code", 'B'.code, bitmap)
        val letter = Glyph('B', "char", 'Y'.code, bitmap)
        val atlas = BitmapGlyphAtlas(listOf(alias, letter))
        assertSame(alias, atlas['B'.code]?.glyph)
        assertSame(letter, atlas['B']?.glyph)
        val names = mutableListOf<String>()
        atlas.layoutText("BXY") { region, _, _ -> names += region.glyph.name }
        assertEquals(listOf("char", "code", "char"), names)
    }

    private class Entry(val key: Int)
}
