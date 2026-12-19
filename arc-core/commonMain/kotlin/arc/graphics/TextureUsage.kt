package arc.graphics

/**
 * Intended image access.
 */
enum class TextureUsage {

    /**
     * Read with a sampler.
     */
    SAMPLED,

    /**
     * Render to a color attachment.
     */
    COLOR_ATTACHMENT,

    /**
     * Render with depth and stencil testing.
     */
    DEPTH_STENCIL_ATTACHMENT
}
