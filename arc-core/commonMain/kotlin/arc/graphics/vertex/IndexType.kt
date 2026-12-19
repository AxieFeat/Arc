package arc.graphics.vertex

/**
 * Unsigned element encoding.
 * @property bytes Size of one index.
 */
enum class IndexType(val bytes: Int) {

    /**
     * Two bytes per index.
     */
    UINT16(2),

    /**
     * Four bytes per index.
     */
    UINT32(4)
}
