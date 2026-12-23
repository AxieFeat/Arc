package arc.graphics.vertex

/**
 * Borrowed geometry. Section offsets count indices for indexed meshes and vertices otherwise.
 */
class Mesh(
    vertices: List<VertexBuffer>,

    /**
     * Optional index interval.
     */
    val indices: IndexBuffer? = null,
    sections: List<MeshSection> = emptyList(),

    /**
     * Local bounds when available.
     */
    val bounds: MeshBounds? = null,

    /**
     * Whether the source geometry is available for acceleration structure builds.
     */
    val rayTracingInput: Boolean = false,

    /**
     * Snapshot used by the graphics pipeline.
     */
    val layout: VertexLayout = VertexLayout(vertices.map { VertexBinding(it.format) })
) {

    /**
     * Vertex streams in binding order.
     */
    val vertices = buildList { addAll(vertices) }

    /**
     * Optional subsets in declaration order.
     */
    val sections = buildList { addAll(sections) }

    /**
     * Primitive topology of every stream.
     */
    val mode = requireNotNull(vertices.firstOrNull()) { "A mesh needs a vertex stream" }.mode

    /**
     * Active index or vertex count.
     */
    val count get() = indices?.count ?: vertices.minOf { it.vertices }

    init {
        require(vertices.size == layout.streams.size && layout.streams.all { it.rate == VertexInputRate.VERTEX })
        require(vertices.all { it.mode == mode }) { "Mixed mesh topology" }
        require(sections.all { it.first <= count - it.count }) { "Mesh section exceeds active range" }
    }

    constructor(vertices: VertexBuffer, indices: IndexBuffer? = null) : this(listOf(vertices), indices)
}
