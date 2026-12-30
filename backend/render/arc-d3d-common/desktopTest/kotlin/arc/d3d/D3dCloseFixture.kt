package arc.d3d

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.graphics.GraphicsDriver
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import arc.window.SurfaceRequest
import arc.window.Win32SurfaceRequest
import arc.window.Win32Window
import arc.window.Window
import arc.window.WindowBackend
import arc.window.WindowDriver
import arc.window.WindowHandler
import java.util.Collections

/**
 * Fake Win32 window and Direct3D bridge attached to the real application lifetime.
 * Device retirements are counted separately from idempotent native close attempts.
 */
internal class D3dCloseFixture {

    private val calls = Collections.synchronizedList(mutableListOf<String>())
    private var deviceActive = false
    var deviceReleases = 0
        private set
    var failNextOpen = false
    var failNextWindow = false

    private val window = d3dTestProxy<Win32Window> { method, _ -> onWindow(method) }
    private val bridge = d3dTestProxy<DxrBridge> { method, _ -> onBridge(method) }
    val driver = D3dApplication(DRIVER_ID, bridge) { calls.add("load") }

    fun snapshot(): List<String> = synchronized(calls) { calls.toList() }

    fun open(): Application {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        ArcRuntime.configure {
            window(windowDriver())
            graphics(graphicsDriver())
            feature(FEATURE) { it.geometry.readback }
        }

        return Application.find().apply { init() }
    }

    private fun windowDriver(): WindowDriver = object : WindowDriver {
        override val id = WINDOW_ID

        override fun factory(request: SurfaceRequest): Window.Factory? {
            if (request !== Win32SurfaceRequest) return null

            return object : Window.Factory {
                override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
                    calls.add("window.factory")
                    return window
                }
            }
        }
    }

    private fun graphicsDriver(): GraphicsDriver = object : GraphicsDriver {
        override val id = DRIVER_ID
        override val surface = Win32SurfaceRequest

        override fun register(provider: ObjectProvider) {
            provider.register<Application.Provider>(driver, overwrite = false)
        }
    }

    private fun onWindow(method: String): Any? {
        return when (method) {
            "create", "close" -> {
                calls.add("window.$method")
                if (method == "create" && failNextWindow) {
                    failNextWindow = false
                    error(FAILED_WINDOW)
                }
                null
            }

            "getHwnd" -> {
                HWND
            }

            "getBackend" -> {
                object : WindowBackend {
                    override val name = WINDOW_ID
                    override val version = "1"
                }
            }

            else -> {
                error("Unexpected window call: $method")
            }
        }
    }

    private fun onBridge(method: String): Any? {
        calls.add("bridge.$method")
        return when (method) {
            "open" -> {
                check(!deviceActive)
                if (failNextOpen) {
                    failNextOpen = false
                    error(FAILED_OPEN)
                }
                deviceActive = true
                "test-device"
            }

            "close" -> {
                if (deviceActive) {
                    deviceActive = false
                    deviceReleases++
                }
                null
            }

            "downlevel" -> {
                false
            }

            "rayFeatures" -> {
                0
            }

            else -> {
                error("Unexpected bridge call: $method")
            }
        }
    }

    companion object {

        const val FAILED_OPEN = "test-device-open"
        const val FAILED_WINDOW = "test-window-open"
        const val FEATURE = "test-owner-feature"
        private const val DRIVER_ID = "test-d3d-close"
        private const val WINDOW_ID = "test-close-window"
        private const val HWND = 42L
    }
}
