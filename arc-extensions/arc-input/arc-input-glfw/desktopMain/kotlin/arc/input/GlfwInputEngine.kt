package arc.input

import arc.window.Window
import java.util.concurrent.Executors

private val input = WindowInputEngine { action -> GlfwInputEngine.executeBinding(action) }

/**
 * Compatibility entry point for applications using the GLFW input extension.
 */
object GlfwInputEngine : InputEngine by input {

    private val executor by lazy { Executors.newSingleThreadExecutor { task -> Thread(task, "arc-input-legacy").apply { isDaemon = true } } }
    var legacyAsyncBindings: Boolean = false

    internal fun executeBinding(action: () -> Unit) {
        if (legacyAsyncBindings) executor.submit(action) else action()
    }

    @JvmStatic
    fun hook(window: Window) = input.hook(window)

    @JvmStatic
    fun unhook() = input.unhook()

    object Provider : InputEngine.Provider {

        override fun provide(): InputEngine = GlfwInputEngine
    }
}
