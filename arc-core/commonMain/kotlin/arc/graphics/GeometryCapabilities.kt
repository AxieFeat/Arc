package arc.graphics

/**
 * Limits include the restrictions of the active implementation and its host address space.
 */
data class GeometryCapabilities(

    /**
     * Maximum addressable byte size of one buffer.
     */
    val maxBufferSize: Long = 0,

    /**
     * Number of simultaneous vertex streams.
     */
    val maxVertexBindings: Int = 0,

    /**
     * Number of available shader input locations.
     */
    val maxVertexAttributes: Int = 0,

    /**
     * Maximum distance in bytes between consecutive records.
     */
    val maxVertexStride: Int = 0,

    /**
     * Maximum byte offset inside one record.
     */
    val maxAttributeOffset: Int = 0,

    /**
     * Both unsigned index types are available.
     */
    val indexed: Boolean = false,

    /**
     * Vertex streams may advance once per instance.
     */
    val instancing: Boolean = false,

    /**
     * Indexed draws support a signed base vertex.
     */
    val baseVertex: Boolean = false,

    /**
     * The selected instance interval may start at a nonzero record.
     */
    val firstInstance: Boolean = false,

    /**
     * Fence-backed transfer destinations are available.
     */
    val readback: Boolean = false,

    /**
     * Maximum records per indexed indirect draw, zero when unavailable.
     */
    val maxIndirectDraws: Int = 0,

    /**
     * A device buffer may supply the draw count.
     */
    val indirectCount: Boolean = false,

    /**
     * Indirect records may select a nonzero first instance.
     */
    val indirectFirstInstance: Boolean = false,

    /**
     * Required byte alignment of a vertex binding stride. A value of one imposes no extra alignment.
     * Attribute format alignment and stride limits still apply.
     */
    val minVertexStrideAlignment: Int = 1,

    /**
     * Triangle fan primitives are available without application-side conversion to triangle lists.
     */
    val triangleFans: Boolean = false
)
