package arc.graphics

/**
 * Faces discarded before fragment processing.
 */
enum class CullMode {

    /**
     * Keeps both faces.
     */
    NONE,

    /**
     * Discards front-facing polygons.
     */
    FRONT,

    /**
     * Discards back-facing polygons.
     */
    BACK,

    /**
     * Discards all polygons.
     */
    FRONT_AND_BACK
}
