package arc.culling

/**
 * Homogeneous clip-space depth interval encoded by a projection matrix.
 * This describes clipping, not whether the projection uses forward or reversed depth.
 */
enum class ClipDepthRange {

    /** OpenGL's default clip-space depth interval, -w through +w. */
    NEGATIVE_ONE_TO_ONE,

    /** Vulkan and Direct3D's clip-space depth interval, zero through +w. */
    ZERO_TO_ONE
}
