package arc.font

class ShapedRun(
    val text: String,
    val direction: FontDirection,
    val size: Float,
    val metrics: FontMetrics,
    glyphs: List<ShapedGlyph>
) {

    val glyphs: List<ShapedGlyph> = glyphs.toList()
}
