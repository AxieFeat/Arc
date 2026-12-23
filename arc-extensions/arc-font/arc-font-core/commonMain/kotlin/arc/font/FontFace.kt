package arc.font

/**
 * A font face is provider-owned. Shape and raster use the same glyph IDs and source font data.
 * A provider documents its thread ownership; no render context or GPU objects are required.
 */
interface FontFace {

    val id: String
    val version: Long

    /**
     * Test coverage of a Unicode code point.
     *
     * @param codepoint Unicode value to look up.
     *
     * @return True when the face provides the requested glyph.
     */
    fun contains(codepoint: Int): Boolean

    /**
     * Read scaled metrics for layout.
     *
     * @param size Requested font size in logical units.
     *
     * @return Font metrics at the requested size.
     */
    fun metrics(size: Float): FontMetrics

    /**
     * Shape a run into glyphs and positions.
     *
     * @param text Source text for the run.
     * @param size Requested font size in logical units.
     * @param direction Reading direction.
     * @param language Language tag for shaping.
     *
     * @return Positioned glyphs for this face.
     */
    fun shape(text: String, size: Float, direction: FontDirection = FontDirection.LTR, language: String = "und"): ShapedRun

    /**
     * Rasterize a glyph for a given display density.
     *
     * @param glyphId Identifier from the shaped run.
     * @param size Requested font size in logical units.
     * @param pixelsPerUnit Scale from logical to physical units.
     *
     * @return Glyph pixels and placement metrics.
     */
    fun rasterize(glyphId: Int, size: Float, pixelsPerUnit: Float = 1f): RasterGlyph
}
