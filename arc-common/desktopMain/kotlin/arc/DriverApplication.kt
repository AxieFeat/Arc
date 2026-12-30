package arc

import arc.annotations.InternalApi
import arc.window.EmptyWindowHandler
import arc.window.Window
import arc.window.WindowException
import kotlin.reflect.KClass

/**
 * Opens the negotiated window before initializing the graphics driver.
 */
abstract class DriverApplication<W : Window>(private val adapter: KClass<W>) : AbstractApplication(), DriverCloseAdmission {

    private var lifetime: DriverLifetime? = null
    private var current: W? = null

    final override val window: W
        get() = checkNotNull(current) { "Window is not initialized yet" }

    final override fun init() {
        check(lifetime == null) { "Application is already initialized" }
        validateInitialization()
        super.init()

        val resources = DriverLifetime()
        lifetime = resources
        try {
            open(resources)
            printStartedMessage()
        } catch (failure: Throwable) {
            runCatching { close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    /**
     * Refuse unsupported initialization conditions before opening the window or allocating any driver resources.
     * Implementations must not acquire resources here.
     */
    @InternalApi
    protected open fun validateInitialization() = Unit

    @Suppress("UNCHECKED_CAST") // The selected window and graphics drivers determine the adapter types.
    private fun open(resources: DriverLifetime) {
        try {
            val created = Window.of("", EmptyWindowHandler, 720, 420)
            resources.defer { created.close() }
            check(adapter.isInstance(created)) { "Window driver must supply a $adapter adapter" }
            current = created as W
            created.create()

            initialize(resources)
        } catch (error: LinkageError) {
            throw WindowException("Missing native dependency for ${backend.name}: ${error.message}", error)
        }
    }

    /**
     * The window is ready. Register device allocations with [lifetime] before the next step.
     *
     * @param lifetime Scope that releases driver resources on shutdown or failure.
     */
    protected abstract fun initialize(lifetime: DriverLifetime)

    /**
     * Refuse an invalid shutdown before changing either the runtime or driver lifetime.
     * Implementations must not release resources here.
     */
    @InternalApi
    protected open fun validateShutdown() = Unit

    @InternalApi
    final override fun checkCloseAdmission() = validateShutdown()

    final override fun close() {
        val resources = lifetime ?: return
        checkCloseAdmission()
        try {
            resources.close()
        } finally {
            current = null
            lifetime = null
        }
    }
}
