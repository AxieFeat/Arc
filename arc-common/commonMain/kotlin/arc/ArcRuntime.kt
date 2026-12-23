package arc

import arc.annotations.InternalApi
import arc.graphics.FeaturePolicy

/**
 * Selects one group of application, window and graphics factories.
 * Configure and use the application on the window owner's thread.
 */
object ArcRuntime {

    private var application: RuntimeApplication? = null
    private var configuring = false

    val catalog: DriverCatalog get() = Arc.single()

    /**
     * Features accepted for the current device. Empty before initialization and after close.
     */
    val enabledFeatures: Set<String> get() = application?.enabledFeatures.orEmpty()

    /**
     * Device creation must happen before the final capability check.
     *
     * @param id Identifier to resolve.
     */
    @InternalApi
    fun requested(id: String) = application?.requests?.get(id) ?: FeaturePolicy.DISABLED

    fun configure(block: DriverConfiguration.() -> Unit) {
        check(!configuring && application?.busy != true) { "Close the current application before configuring drivers" }
        check(Arc.factoryProvider() === ArcObjectProvider) { "Install ArcObjectProvider before configuring drivers" }

        configuring = true
        try {
            val configuration = DriverConfiguration(catalog.copy()).apply(block)
            val candidates = configuration.candidates(ArcObjectProvider::log)
            application = RuntimeApplication(configuration, candidates)
        } finally {
            configuring = false
        }
    }
}
