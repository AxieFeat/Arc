package arc.display

import arc.input.mouse.SimpleVirtualMouse
import arc.input.mouse.VirtualMouseInput
import arc.util.provider.ObjectProvider
import arc.util.provider.register
import kotlin.jvm.JvmStatic

/**
 * Factory provider for the display extension.
 */
object SimpleDisplayExtension {

    /**
     * Registers the display and its virtual mouse.
     *
     * @param provider Registry of engine factories.
     */
    @JvmStatic
    fun bootstrap(provider: ObjectProvider) {
        provider.register<Display.Factory>(SimpleDisplay.Factory)
        provider.register<VirtualMouseInput.Factory>(SimpleVirtualMouse.Factory)
    }
}
