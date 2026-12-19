package arc.graphics.vertex

/**
 * Select when a binding advances.
 */
enum class VertexInputRate {

    /**
     * Advance for every vertex.
     */
    VERTEX,

    /**
     * Advance once per instance.
     */
    INSTANCE
}
