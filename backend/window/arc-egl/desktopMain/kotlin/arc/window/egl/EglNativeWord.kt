package arc.window.egl

internal enum class EglNativeWord {

    WORD32,
    WORD64;

    companion object {

        fun forPointerWidth(bytes: Long): EglNativeWord {
            return when (bytes) {
                Int.SIZE_BYTES.toLong() -> WORD32
                Long.SIZE_BYTES.toLong() -> WORD64
                else -> throw UnsupportedOperationException("Unsupported EGL native pointer width: $bytes")
            }
        }

        fun narrow(value: Long): Int {
            require(value ushr Int.SIZE_BITS == 0L) { "EGL handle does not fit an unsigned 32-bit native word" }
            return value.toInt()
        }

        fun widen(value: Int): Long = Integer.toUnsignedLong(value)
    }
}
