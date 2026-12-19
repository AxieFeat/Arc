package arc.graphics

import korlibs.math.geom.Matrix4

/**
 * Store a column-major transform in the first sixteen words of a dispatch.
 *
 * @param words Destination for sixteen column-major floating-point bit patterns.
 */
@Suppress("MagicNumber") // Slots follow the column-major 4x4 shader layout.
fun Matrix4.storeColumns(words: IntArray) {
    words[0] = v00.toBits()
    words[1] = v10.toBits()
    words[2] = v20.toBits()
    words[3] = v30.toBits()
    words[4] = v01.toBits()
    words[5] = v11.toBits()
    words[6] = v21.toBits()
    words[7] = v31.toBits()
    words[8] = v02.toBits()
    words[9] = v12.toBits()
    words[10] = v22.toBits()
    words[11] = v32.toBits()
    words[12] = v03.toBits()
    words[13] = v13.toBits()
    words[14] = v23.toBits()
    words[15] = v33.toBits()
}
