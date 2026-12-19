@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.window.canvas

internal external interface BrowserInput : JsAny {

    val visible: Boolean
    val width: Float
    val pixelsX: Int
    val pixelsY: Int
    val horizontal: Float
    val vertical: Float
    val dx: Float
    val dy: Float

    fun resize(w: Int, h: Int)
    fun request(callback: (Double) -> Unit)
    fun cancel()
    fun clear()
    fun close()
}
