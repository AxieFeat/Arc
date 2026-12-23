package arc.graphics

/**
 * Polygon rasterization mode.
 */
enum class PolygonMode {

    /**
     * Rasterizes filled polygons.
     */
    FILL,

    /**
     * Rasterizes polygon edges.
     */
    LINE,

    /**
     * Rasterizes polygon vertices.
     */
    POINT
}
