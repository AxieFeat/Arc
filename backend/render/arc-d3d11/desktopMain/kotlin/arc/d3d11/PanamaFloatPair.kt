package arc.d3d11

/**
 * Two exact float words in one nonnullable inline value. The clear call keeps its original four native floats
 * without allocating an array or color record on the render path.
 */
@JvmInline
internal value class PanamaFloatPair private constructor(private val words: Long) {

    val first: Float get() = Float.fromBits(words.toInt())
    val second: Float get() = Float.fromBits((words ushr Int.SIZE_BITS).toInt())

    companion object {

        private const val LOW_WORD = 0xFFFF_FFFFL

        fun of(first: Float, second: Float): PanamaFloatPair = PanamaFloatPair(
            (first.toRawBits().toLong() and LOW_WORD) or (second.toRawBits().toLong() shl Int.SIZE_BITS)
        )
    }
}
