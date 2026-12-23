package arc

import arc.graphics.FeaturePolicy
import arc.graphics.GraphicsDriver
import arc.graphics.RenderCapabilities
import arc.window.WindowDriver

/**
 * Configuration for one application. Candidate registrations are local to this selection.
 */
class DriverConfiguration internal constructor(private val catalog: DriverCatalog) {

    private var window: String? = null
    private var graphics: String? = null
    private val features = mutableMapOf<String, Feature>()
    private var profile = FeaturePolicy.AUTO
    internal val requests get() = features.mapValues { it.value.policy ?: profile }

    fun register(driver: WindowDriver) = catalog.register(driver)

    fun register(driver: GraphicsDriver) = catalog.register(driver)

    fun window(driver: WindowDriver) {
        register(driver)
        window(driver.id)
    }

    fun graphics(driver: GraphicsDriver) {
        register(driver)
        graphics(driver.id)
    }

    fun window(id: String) {
        require(window == null) { "Window driver is already selected" }
        window = id
    }

    fun graphics(id: String) {
        require(graphics == null) { "Graphics driver is already selected" }
        graphics = id
    }

    fun profile(policy: FeaturePolicy) {
        profile = policy
    }

    /**
     * Test the negotiated device capabilities before drawing. The explicit policy overrides
     * the profile. A disabled feature is never probed.
     *
     * @param id Identifier to resolve.
     * @param policy Explicit policy overriding the profile default.
     * @param enabled Explicit feature switch, when supplied.
     * @param supported Predicate evaluated against the selected device capabilities.
     */
    fun feature(
        id: String,
        policy: FeaturePolicy? = null,
        enabled: Boolean? = null,
        supported: (RenderCapabilities) -> Boolean
    ) {
        require(id.isNotBlank() && id !in features) { "Invalid or duplicate feature '$id'" }
        val explicit = if (policy == null && enabled == null) null else FeaturePolicy.resolve(profile, policy, enabled)
        features[id] = Feature(explicit, supported)
    }

    internal fun candidates(log: (String) -> Unit): List<DriverPair> {
        return catalog.resolve(window ?: DriverCatalog.AUTO, graphics ?: DriverCatalog.AUTO, log)
    }

    internal fun resolveFeatures(capabilities: RenderCapabilities): Set<String> {
        val enabled = mutableSetOf<String>()
        for ((id, feature) in features) {
            val policy = feature.policy ?: profile
            if (policy == FeaturePolicy.DISABLED) continue
            if (feature.supported(capabilities)) {
                enabled += id
            } else {
                check(policy != FeaturePolicy.REQUIRED) { "Required feature '$id' is unavailable" }
            }
        }
        return enabled
    }

    private class Feature(val policy: FeaturePolicy?, val supported: (RenderCapabilities) -> Boolean)
}
