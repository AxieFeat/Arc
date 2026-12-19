package arc.graphics

/**
 * Default raster state permits ordinary filled UI/overlay triangles regardless of application raster state.
 *
 * @property polygonMode Controls polygon filling.
 * @property discard Disables rasterization when true.
 * @property logicOperation Enables the current color logic operation.
 * @property alphaToCoverage Enables multisample alpha coverage.
 * @property sampleCoverage Enables the current sample coverage value.
 * @property sampleMask Enables the current sample mask.
 * @property clipDistances Enabled shader clip-distance indices.
 */
data class RasterState(
    val polygonMode: PolygonMode = PolygonMode.FILL,
    val discard: Boolean = false,
    val logicOperation: Boolean = false,
    val alphaToCoverage: Boolean = false,
    val sampleCoverage: Boolean = false,
    val sampleMask: Boolean = false,
    val clipDistances: Set<Int> = emptySet(),
) {

    init {
        require(clipDistances.all { it >= 0 }) { "Clip-distance indices must be nonnegative" }
    }
}
