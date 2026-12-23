package arc.graphics

/**
 * Independent RGB and alpha blending configuration.
 *
 * @property enabled Enables blending rather than replacing the destination.
 * @property sourceColor Source RGB factor.
 * @property destinationColor Destination RGB factor.
 * @property sourceAlpha Source alpha factor.
 * @property destinationAlpha Destination alpha factor.
 * @property colorEquation RGB combination rule.
 * @property alphaEquation Alpha combination rule.
 */
data class BlendState(
    val enabled: Boolean = true,
    val sourceColor: BlendFactor = BlendFactor.ONE,
    val destinationColor: BlendFactor = BlendFactor.ONE_MINUS_SOURCE_ALPHA,
    val sourceAlpha: BlendFactor = BlendFactor.ONE,
    val destinationAlpha: BlendFactor = BlendFactor.ONE_MINUS_SOURCE_ALPHA,
    val colorEquation: BlendEquation = BlendEquation.ADD,
    val alphaEquation: BlendEquation = BlendEquation.ADD,
) {

    companion object {

        /**
         * Source-over blending for colors already multiplied by alpha.
         */
        val PREMULTIPLIED_ALPHA = BlendState()

        /**
         * Source-over blending for straight-alpha colors.
         */
        val STRAIGHT_ALPHA = BlendState(sourceColor = BlendFactor.SOURCE_ALPHA)

        /**
         * Replaces destination values without blending.
         */
        val DISABLED = BlendState(enabled = false)
    }
}
