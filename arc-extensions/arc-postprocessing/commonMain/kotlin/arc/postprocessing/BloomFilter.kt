package arc.postprocessing

/** Execution strategy for the full-resolution HDR glow enabled by [Effect.BLOOM]. */
enum class BloomFilter {

    /** Evaluate the original 7 × 7 filter in one pass without an intermediate texture. */
    DIRECT,

    /**
     * Evaluate the same kernel as two seven-tap passes. This trades an additional full-resolution
     * RGBA16F temporary (eight bytes per pixel before reuse) for fewer texture samples. The glow
     * can differ by half-float rounding; the brightness threshold, tap spacing and radius stay the same.
     */
    SEPARABLE
}
