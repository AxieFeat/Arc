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
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** No Win32 calls or physical GPU: prove public initialization and the native-owner boundary with fake collaborators. */
internal class D3dRenderOwnershipTest {

    @Test
    fun rejectsVirtualInitAndRetries() {
        val calls = mutableListOf<String>()
        val window = d3dTestProxy<Win32Window> { method, _ ->
            when (method) {
                "create", "close" -> {
                    calls.add("window.$method")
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
        val bridge = d3dTestProxy<DxrBridge> { method, _ ->
            calls.add("bridge.$method")
            when (method) {
                "open" -> "test-device"
                "downlevel" -> false
                "rayFeatures" -> 0
                "close" -> null
                else -> error("Unexpected bridge call: $method")
            }
        }
        val application = D3dApplication(DRIVER_ID, bridge) { calls.add(LOAD) }

        configure(window, application) { calls.add(WINDOW_FACTORY) }
        val publicApplication = Application.find()
        try {
            val failure = onVirtual { publicApplication.init() }
            assertTrue(PLATFORM_OWNER in failure.message.orEmpty())
            assertTrue(calls.isEmpty(), "Virtual initialization reached a window or native owner: $calls")
            assertEquals(emptySet<String>(), ArcRuntime.enabledFeatures)

            publicApplication.init()
            assertTrue(publicApplication.renderContext.capabilities.geometry.readback)
        } finally {
            publicApplication.close()
        }

        assertEquals(listOf(WINDOW_FACTORY, "window.create", LOAD, "bridge.open", "bridge.downlevel", "bridge.rayFeatures",
                "bridge.close", "window.close"), calls)
    }

    @Test
    fun rejectsVirtualContext() {
        val window = d3dTestProxy<Win32Window> { method, _ -> error("Unexpected window call: $method") }
        val bridge = d3dTestProxy<DxrBridge> { method, _ -> error("Unexpected bridge call: $method") }

        val failure = onVirtual { D3dContext(window, "d3d12", bridge, 1) {} }
        assertTrue(PLATFORM_OWNER in failure.message.orEmpty())
    }

    private fun configure(adapter: Win32Window, application: D3dApplication, createWindow: () -> Unit) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        ArcRuntime.configure {
            window(object : WindowDriver {
                override val id = WINDOW_ID

                override fun factory(request: SurfaceRequest): Window.Factory? {
                    if (request !== Win32SurfaceRequest) return null

                    return object : Window.Factory {
                        override fun create(name: String, handler: WindowHandler, width: Int, height: Int, isResizable: Boolean): Window {
                            createWindow()
                            return adapter
                        }
                    }
                }
            })
            graphics(object : GraphicsDriver {
                override val id = DRIVER_ID
                override val surface = Win32SurfaceRequest

                override fun register(provider: ObjectProvider) {
                    provider.register<Application.Provider>(application, overwrite = false)
                }
            })
        }
    }

    private fun onVirtual(action: () -> Unit): IllegalStateException {
        val task = FutureTask { runCatching(action).exceptionOrNull() }
        Thread.ofVirtual().start(task)

        return assertIs<IllegalStateException>(task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
    }

    private companion object {

        const val PLATFORM_OWNER = "platform render thread"
        const val WINDOW_ID = "test-window"
        const val DRIVER_ID = "test-d3d"
        const val WINDOW_FACTORY = "window.factory"
        const val LOAD = "load"
        const val HWND = 42L
        const val TIMEOUT_SECONDS = 5L
    }
}
