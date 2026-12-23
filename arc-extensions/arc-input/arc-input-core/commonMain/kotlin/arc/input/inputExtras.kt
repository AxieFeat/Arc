@file:JvmSynthetic

package arc.input

import arc.Application
import arc.input.keyboard.KeyboardInput
import arc.input.mouse.MouseInput
import kotlin.jvm.JvmSynthetic

/**
 * Get mouse input in current input engine.
 */
@get:JvmSynthetic
val Application.mouse: MouseInput
    get() = InputEngine.find().mouse

/**
 * Get keyboard input in current input engine.
 */
@get:JvmSynthetic
val Application.keyboard: KeyboardInput
    get() = InputEngine.find().keyboard
