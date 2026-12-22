package arc.input

import arc.Arc.single
import arc.input.gamepad.Gamepads
import arc.input.keyboard.KeyboardInput
import arc.input.mouse.MouseInput
import arc.annotations.InternalApi
import kotlin.jvm.JvmStatic

/**
 * This interface represents input engine.
 */
interface InputEngine {

    /** Physical gamepads, sampled explicitly once per frame; empty when unsupported. */
    val gamepads: Gamepads get() = Gamepads.NONE

    /**
     * Unmasked physical polling is an explicit opt-in, unsuitable for gameplay behind UI.
     */
    val physicalKeyboard: KeyboardInput get() = keyboard
    val physicalMouse: MouseInput get() = mouse

    /**
     * Mouse input in this engine.
     */
    val mouse: MouseInput

    /**
     * Keyboard input in this engine.
     */
    val keyboard: KeyboardInput

    @InternalApi
    interface Provider {

        fun provide(): InputEngine
    }

    companion object {

        /**
         * Find specific implementation of [InputEngine] in current context.
         *
         * @return Instance of [InputEngine].
         */
        @JvmStatic
        fun find(): InputEngine {
            return single<Provider>().provide()
        }
    }
}
