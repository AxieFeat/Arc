package arc.graphics.vertex

/**
 * Contiguous group of primitives.
 * @property first First index or vertex.
 * @property count Number of indices or vertices.
 */
data class MeshSection(val first: Int, val count: Int) {

    init {
        require(first >= 0 && count >= 0) { "Negative mesh section" }
    }
}
