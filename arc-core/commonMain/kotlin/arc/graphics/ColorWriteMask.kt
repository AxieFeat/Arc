package arc.graphics

/**
 * Selects color attachment channels that may be written.
 *
 * @property red Enables red writes.
 * @property green Enables green writes.
 * @property blue Enables blue writes.
 * @property alpha Enables alpha writes.
 */
data class ColorWriteMask(
    val red: Boolean = true,
    val green: Boolean = true,
    val blue: Boolean = true,
    val alpha: Boolean = true,
) {

    companion object {

        /**
         * Allows every color channel to be written.
         */
        val ALL = ColorWriteMask()

        /**
         * Preserves every color channel, including during stencil-only draws.
         */
        val NONE = ColorWriteMask(false, false, false, false)
    }
}
