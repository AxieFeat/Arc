package arc.d3d

import arc.AbstractApplicationBackend
import arc.Application
import arc.DriverApplication
import arc.DriverLifetime
import arc.device.GPU
import arc.device.OshiDevice
import arc.graphics.RgbaImage
import arc.window.Win32Window
import io.github.oshai.kotlinlogging.KotlinLogging

internal class D3dApplication(
    private val driver: String,
    private val bridge: D3dBridge,
    private val load: () -> Unit
) : DriverApplication<Win32Window>(Win32Window::class), Application.Provider {

    override val logger = KotlinLogging.logger {}
    private var profile = ""
    private var current: D3dContext? = null

    // The logical lifetime also owns the window and survives a failed device recreation.
    @Volatile
    private var owner: Thread? = null

    override val renderContext get() = checkNotNull(current) { "Direct3D is closed" }

    override val backend = object : AbstractApplicationBackend(driver, object : OshiDevice() {

        override fun findUsedGpu(): GPU? = gpu.find { profile.startsWith(it.name.trim(), ignoreCase = true) }
    }) {

        override val version get() = profile
    }

    override fun provide(): Application = this

    override fun validateInitialization() {
        // DriverApplication has already refused an active lifetime. Replace the previous inert owner.
        owner = d3dRenderThread()
    }

    override fun initialize(lifetime: DriverLifetime) {
        load()
        open()
        lifetime.defer { release() }
    }

    override fun validateShutdown() {
        check(owner === Thread.currentThread()) { "Direct3D closure requires the owning platform render thread" }
    }

    private fun open() {
        profile = bridge.open(window.hwnd, java.lang.Boolean.getBoolean("arc.d3d.debug"))
        try {
            current = D3dContext(window, driver, bridge, generations.incrementAndGet()) {
                release()
                open()
            }
        } catch (failure: Throwable) {
            runCatching { bridge.close() }.onFailure(failure::addSuppressed)
            throw failure
        }
    }

    private fun release() {
        current?.invalidate()
        current = null
        bridge.close()
    }

    override fun captureFrame(): RgbaImage = renderContext.capture()
}
