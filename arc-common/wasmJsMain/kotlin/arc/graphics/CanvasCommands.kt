@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

/**
 * JavaScript implementation owns its GPU objects, including partially constructed resources.
 */
external interface CanvasCommands : JsAny {

    fun begin()

    @Suppress("LongParameterList") // Match the canvas bridge draw signature.
    fun draw(first: Int, count: Int, instances: Int, x: Float, y: Float, z: Float, w: Float)

    fun end()

    fun close()
}
