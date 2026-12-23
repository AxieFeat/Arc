package arc.input

import arc.util.provider.ObjectProvider
import arc.util.provider.register
import kotlin.jvm.JvmStatic

/**
 * Registers the shared input engine for a desktop application using SDL.
 * Hook the returned engine after opening the application's window.
 */
object SdlInputExtension {

    @JvmStatic
    fun bootstrap(provider: ObjectProvider): WindowInputEngine {
        val input = WindowInputEngine()
        provider.register<InputEngine.Provider>(input)

        return input
    }
}
