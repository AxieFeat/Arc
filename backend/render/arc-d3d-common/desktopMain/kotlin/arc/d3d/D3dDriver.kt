package arc.d3d

import arc.AbstractApplicationBackend
import arc.Application
import arc.DriverApplication
import arc.DriverLifetime
import arc.annotations.InternalApi
import arc.device.GPU
import arc.device.OshiDevice
import arc.graphics.GraphicsDriver
import arc.graphics.RgbaImage
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import arc.window.Win32SurfaceRequest
import arc.window.Win32Window
import io.github.oshai.kotlinlogging.KotlinLogging
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicLong

@InternalApi
class D3dDriver(override val id: String, private val bridge: D3dBridge) : GraphicsDriver {

    override val surface = Win32SurfaceRequest

    private val library by lazy {
        val os = System.getProperty("os.name")
        val arch = System.getProperty("os.arch")
        check(os.startsWith("Windows") && arch in setOf("amd64", "x86_64")) { "$id requires Windows x64, found $os $arch" }

        val file = Files.createTempFile("arc-$id-", ".dll")
        file.toFile().deleteOnExit()
        val input = checkNotNull(javaClass.getResourceAsStream("/windows-x64/arc-$id.dll")) { "Missing Windows x64 bridge for $id" }
        input.use { stream -> Files.newOutputStream(file).use { stream.copyTo(it) } }
        System.load(file.toAbsolutePath().toString())
    }

    fun loadLibrary() = library

    override fun register(provider: ObjectProvider) {
        val application = D3dApplication(id, bridge, ::loadLibrary)
        provider.register<Application.Provider>(application, overwrite = false)
    }
}

private class D3dApplication(
    private val driver: String,
    private val bridge: D3dBridge,
    private val load: () -> Unit
) : DriverApplication<Win32Window>(Win32Window::class), Application.Provider {

    override val logger = KotlinLogging.logger {}
    private var profile = ""
    private var current: D3dContext? = null

    override val renderContext get() = checkNotNull(current) { "Direct3D is closed" }

    override val backend = object : AbstractApplicationBackend(driver, object : OshiDevice() {
        override fun findUsedGpu(): GPU? = gpu.find { profile.startsWith(it.name.trim(), ignoreCase = true) }
    }) {
        override val version get() = profile
    }

    override fun provide(): Application = this

    override fun initialize(lifetime: DriverLifetime) {
        load()
        open()
        lifetime.defer { release() }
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

private val generations = AtomicLong()
