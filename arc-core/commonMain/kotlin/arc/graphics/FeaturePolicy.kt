package arc.graphics

/**
 * Policy for an optional rendering feature, evaluated before the first frame.
 */
enum class FeaturePolicy {

    /**
     * Enable when supported by the selected device.
     */
    AUTO,

    /**
     * Reject a device that cannot provide the requested feature.
     */
    REQUIRED,

    /**
     * Skip the feature and its resources.
     */
    DISABLED;

    companion object {

        /**
         * Explicit effect settings take priority over a profile. Enabling an effect by itself
         * allows automatic selection, while a required effect cannot be turned off.
         *
         * @param profile Default policy supplied by the selected profile.
         * @param policy Explicit policy overriding the profile default.
         * @param enabled Explicit feature switch, when supplied.
         *
         * @return Effective policy after applying explicit overrides.
         */
        fun resolve(profile: FeaturePolicy, policy: FeaturePolicy? = null, enabled: Boolean? = null): FeaturePolicy {
            if (enabled == null) return policy ?: profile
            if (enabled) {
                require(policy != DISABLED) { "A disabled feature cannot be enabled" }
                return policy ?: AUTO
            }

            require(policy == null || policy == DISABLED) { "Feature policy $policy conflicts with enabled=false" }
            return DISABLED
        }
    }
}
