package arc.samples

import arc.graphics.RgbaImage

internal class FrameDiff(val image: RgbaImage, val mismatches: Int)

/**
 * Allow one pixel of coverage variation along the triangle only. Colors must still match exactly.
 *
 * @param actual Frame read back from the device.
 *
 * @return Coverage and color differences relative to this reference.
 */
internal fun RgbaImage.compareFrame(actual: RgbaImage): FrameDiff {
    require(width == actual.width && height == actual.height) { "Frame sizes differ" }
    val diff = ByteArray(pixels.size)
    var mismatches = 0
    val triangle = ControlFrame.TRIANGLE_COLOR or 0xFF000000.toInt()

    for (y in 0 until height) {
        for (x in 0 until width) {
            val expected = argb(x, y)
            val received = actual.argb(x, y)
            val offset = (y * width + x) * 4
            diff[offset + 3] = -1
            if (expected == received) continue

            if ((expected == triangle || received == triangle) && hasNeighbor(x, y, received)) {
                diff[offset + 1] = -1
            } else {
                diff[offset] = -1
                mismatches++
            }
        }
    }
    return FrameDiff(RgbaImage(width, height, diff), mismatches)
}

private fun RgbaImage.hasNeighbor(x: Int, y: Int, color: Int): Boolean {
    for (row in maxOf(0, y - 1)..minOf(y + 1, height - 1)) {
        for (column in maxOf(0, x - 1)..minOf(x + 1, width - 1)) {
            if (argb(column, row) == color) return true
        }
    }
    return false
}
