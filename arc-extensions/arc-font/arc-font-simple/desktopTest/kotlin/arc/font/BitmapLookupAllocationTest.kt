package arc.font

import com.sun.management.ThreadMXBean
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.condition.EnabledIfSystemProperty
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertTrue

/** Measures CPU heap allocations when bitmap layout resolves ordinary Unicode characters, not time spent drawing text. */
@EnabledIfSystemProperty(named = "arc.tests.bitmapGlyphAllocations", matches = "true")
class BitmapLookupAllocationTest {

    @Test
    fun keepsLookupsUnboxed() {
        val meter = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
        assumeTrue(meter != null && meter.isThreadAllocatedMemorySupported)
        val enabled = meter.isThreadAllocatedMemoryEnabled
        try {
            meter.isThreadAllocatedMemoryEnabled = true
            val bitmap = listOf(listOf(true))
            val ascii = (' '..'~').map { Glyph(it, codepoint = it.code, pattern = bitmap) }
            val cyrillic = ('А'..'я').map { Glyph(it, codepoint = it.code, pattern = bitmap) }
            val earth = Glyph('\u0000', codepoint = 0x1F30D, pattern = bitmap)
            val text = "Привет мир".repeat(REPEATS)
            val missing = BitmapGlyphAtlas(ascii)
            val mixed = BitmapGlyphAtlas(ascii + cyrillic + earth)
            checkAllocations(meter, missing, text, REPEATS)
            checkAllocations(meter, mixed, text, text.length)
            checkAllocations(meter, mixed, "A🌍Ж🌙🦊B".repeat(REPEATS), 4 * REPEATS)
        } finally {
            meter.isThreadAllocatedMemoryEnabled = enabled
        }
    }

    private fun checkAllocations(meter: ThreadMXBean, atlas: BitmapGlyphAtlas, text: String, expected: Int) {
        repeat(WARMUP) { check(atlas.layoutText(text) { _, _, _ -> }.glyphCount == expected) }
        var lowest = Long.MAX_VALUE
        repeat(TRIALS) {
            val before = meter.currentThreadAllocatedBytes
            repeat(SAMPLES) { check(atlas.layoutText(text) { _, _, _ -> }.glyphCount == expected) }
            lowest = minOf(lowest, meter.currentThreadAllocatedBytes - before)
        }
        val count = SAMPLES.toLong() * text.codePointCount(0, text.length)
        println("Bitmap font: $lowest JVM heap bytes across $count Unicode lookups ($SAMPLES labels, $expected glyphs each)")
        assertTrue(lowest <= SAMPLES.toLong() * MAX_BYTES_PER_LABEL, "Unexpected per-codepoint allocations: $lowest bytes")
    }

    private companion object {

        const val REPEATS = 128
        const val WARMUP = 1024
        const val SAMPLES = 512
        const val TRIALS = 3
        const val MAX_BYTES_PER_LABEL = 128
    }
}
