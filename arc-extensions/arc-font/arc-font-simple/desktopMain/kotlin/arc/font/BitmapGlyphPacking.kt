package arc.font

import arc.font.BitmapGlyphAtlas.Region
import kotlin.math.abs

/** Height-sorted shelves. A shared, zero-filled texel separates neighboring glyphs, including across wrapping edges. */
internal class BitmapGlyphPacking private constructor(
    private val shelfWidth: Int,
    val width: Int,
    val height: Int,
    val gapX: Int,
    val gapY: Int
) {

    private val envelopeHeight = powerOfTwo(height)
    private val envelopeArea = shelfWidth * envelopeHeight
    private val imbalance = abs(shelfWidth - envelopeHeight)

    private fun isPreferred(other: BitmapGlyphPacking?): Boolean {
        return other == null || envelopeArea < other.envelopeArea || envelopeArea == other.envelopeArea && imbalance < other.imbalance
    }

    companion object {

        const val MAX_SIDE = 8192

        fun place(regions: List<Region>, widest: Int): BitmapGlyphPacking {
            val sorted = regions.sortedByDescending { it.height }
            val packing = fit(sorted, widest, 1, 1) ?: fitOneAxis(sorted, widest) ?: fit(sorted, widest, 0, 0)
            requireNotNull(packing) { "The glyphs do not fit a ${MAX_SIDE}x$MAX_SIDE shelf atlas" }
            scan(sorted, packing.shelfWidth, packing.gapX, packing.gapY, place = true)
            return packing
        }

        private fun fitOneAxis(sorted: List<Region>, widest: Int): BitmapGlyphPacking? {
            val horizontal = fit(sorted, widest, 1, 0)
            val vertical = fit(sorted, widest, 0, 1)
            return if (horizontal != null && horizontal.isPreferred(vertical)) horizontal else vertical
        }

        private fun fit(sorted: List<Region>, widest: Int, gapX: Int, gapY: Int): BitmapGlyphPacking? {
            var best: BitmapGlyphPacking? = null
            var candidate = powerOfTwo(widest + gapX)
            while (candidate <= MAX_SIDE) {
                val packing = scan(sorted, candidate, gapX, gapY, place = false)
                if (packing != null && packing.isPreferred(best)) best = packing
                candidate *= 2
            }
            return best
        }

        private fun scan(sorted: List<Region>, shelf: Int, gapX: Int, gapY: Int, place: Boolean): BitmapGlyphPacking? {
            var x = 0
            var y = 0
            var right = 0
            var shelfHeight = 0
            for (region in sorted) {
                if (region.width == 0 || region.height == 0) continue
                val width = region.width + gapX
                val height = region.height + gapY
                if (x + width > shelf) {
                    x = 0
                    y += shelfHeight
                    shelfHeight = 0
                }
                if (y + height > MAX_SIDE) return null
                if (place) {
                    region.x = x
                    region.y = y
                }
                x += width
                right = maxOf(right, x)
                shelfHeight = maxOf(shelfHeight, height)
            }
            // Choose compact shelf envelopes, but upload only the used rectangle (not the next pair of powers of two).
            return BitmapGlyphPacking(shelf, maxOf(1, right), maxOf(1, y + shelfHeight), gapX, gapY)
        }

        private fun powerOfTwo(value: Int): Int = if (value <= 1) 1 else Integer.highestOneBit(value - 1) * 2
    }
}
