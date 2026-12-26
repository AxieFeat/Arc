package arc.graphics

/**
 * One synchronous linear color transfer and its measured state.
 * Observations are independent of later reads and survive context release.
 */
public interface LinearReadback {

    /**
     * Caller-owned interleaved RGBA samples in tight rows starting at the top left.
     */
    public val samples: FloatArray

    /**
     * Color limiting policy observed before changing transfer state.
     */
    public val clampBefore: Clamp

    /**
     * Color limiting policy observed immediately before sampling the source.
     */
    public val clampDuring: Clamp

    /**
     * Color limiting policy observed after restoring transfer state.
     */
    public val clampAfter: Clamp

    /**
     * Whether the measured packing layout, transfer destination and source selection match their initial values.
     * A mismatch aborts the read before the result can escape.
     */
    public val isPackRestored: Boolean

    /**
     * Policy for limiting transferred color components to the unit interval.
     */
    public enum class Clamp {

        /**
         * Preserve the full range of the source.
         */
        DISABLED,

        /**
         * Limit all sources to the unit interval.
         */
        ENABLED,

        /**
         * Limit only fixed-point sources to the unit interval.
         */
        FIXED_POINT_ONLY
    }
}
