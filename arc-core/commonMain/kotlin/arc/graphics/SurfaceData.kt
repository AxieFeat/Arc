package arc.graphics

/**
 * A compute dispatch initializes binding zero. The fragment stage reads that buffer
 * and a table of immutable storage buffers at binding one. Each entry contains 32-bit words.
 *
 * @property kernel Compute source that initializes all words read by the fragment shader.
 * @property words Number of 32-bit output elements.
 * @property groups Workgroups in the horizontal dimension.
 * @property table Initial contents of each descriptor in binding one.
 * @property separateQueue Submit the producer to a second queue.
 * @property textures Optional immutable array of nearest-filtered RGBA8 images at binding two.
 * @property parameterWords Number of 32-bit compute parameters. Zero selects one-time initialization.
 */
class SurfaceData(
    val kernel: String,
    val words: Int,
    val groups: Int,
    val table: List<IntArray>,
    val separateQueue: Boolean = false,
    val textures: List<RgbaImage> = emptyList(),
    val parameterWords: Int = 0
) {

    init {
        require(kernel.isNotBlank() && words in 1..Int.MAX_VALUE / Int.SIZE_BYTES && groups > 0)
        require(parameterWords in 0..Int.MAX_VALUE / Int.SIZE_BYTES)
        require(table.isNotEmpty() && table.none { it.isEmpty() })
    }
}
