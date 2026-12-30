package arc

import arc.util.provider.provideSingle
import arc.util.provider.register
import arc.window.Window
import kotlinx.io.files.Path

/**
 * Application.find() stays stable while automatic selection tries the available pairs.
 * A successful initialization pins the driver for this application's entire lifetime.
 */
internal class RuntimeApplication(
    private val configuration: DriverConfiguration,
    private val candidates: List<DriverPair>
) : Application, Application.Provider {

    private var selected = candidates.first()
    private var delegate = select(selected)
    private var pinned = false
    private var opened: Window? = null

    var busy = false
        private set

    var enabledFeatures = emptySet<String>()
        private set

    val requests = configuration.requests

    override val backend get() = delegate.backend
    override val window get() = checkNotNull(opened) { "Window is not initialized yet" }
    override val renderContext get() = running().renderContext
    override val locationSpace get() = delegate.locationSpace

    override fun provide(): Application = this

    private fun running(): Application {
        check(opened != null) { "Application is not initialized" }
        return delegate
    }

    private fun select(pair: DriverPair): Application {
        val bindings = ObjectBindings(strict = true)
        bindings.register(pair.factory)
        pair.graphics.register(bindings)
        val application = bindings.provideSingle<Application.Provider>().provide()

        ArcObjectProvider.publish(bindings, this)
        selected = pair
        return application
    }

    override fun init() {
        check(!busy) { "Application is already initialized" }
        check(Application.find() === this) { "Application has been replaced by a new configuration" }

        busy = true
        try {
            initialize()
        } finally {
            if (opened == null) busy = false
        }
    }

    private fun initialize() {
        var failure: Throwable? = null
        val attempts = if (pinned) listOf(selected) else candidates
        for (pair in attempts) {
            if (selected !== pair) delegate = select(pair)
            ArcObjectProvider.log("Trying $pair")
            try {
                open(pair)
                return
            } catch (error: Exception) {
                ArcObjectProvider.log("Rejected $pair, ${error.message}")
                if (attempts.size == 1 || error.suppressedExceptions.isNotEmpty()) throw error
                if (failure == null) failure = error else failure.addSuppressed(error)
            }
        }
        throw IllegalStateException("Could not initialize any of ${attempts.joinToString()}", failure)
    }

    private fun open(pair: DriverPair) {
        try {
            delegate.init()
            val features = configuration.resolveFeatures(delegate.renderContext.capabilities)
            val window = ApplicationWindow(delegate.window)
            ArcObjectProvider.log("Selected $pair")
            enabledFeatures = features
            opened = window
            pinned = true
        } catch (failure: Throwable) {
            runCatching { delegate.close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    override fun openURL(url: String) = delegate.openURL(url)

    override fun openFolder(folder: Path) = delegate.openFolder(folder)

    override fun captureFrame() = running().captureFrame()

    override fun screenshot(folder: Path, name: String) = running().screenshot(folder, name)

    override fun close() {
        if (opened == null) return
        (delegate as? DriverCloseAdmission)?.checkCloseAdmission()

        opened = null
        enabledFeatures = emptySet()
        try {
            delegate.close()
        } finally {
            busy = false
        }
    }

    private inner class ApplicationWindow(window: Window) : Window by window {

        override fun close() {
            if (opened === this) this@RuntimeApplication.close()
        }
    }
}
