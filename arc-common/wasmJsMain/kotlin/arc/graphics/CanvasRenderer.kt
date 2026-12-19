@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

/**
 * The browser owns presentation. The renderer owns the buffers of one canvas context.
 */
interface CanvasRenderer : AutoCloseable {

    val driver: String

    fun begin()

    fun triangles(first: Int, count: Int, instances: Int, constants: FloatArray)

    fun end()
}

/**
 * Upload a contiguous typed array once, outside the render loop.
 *
 * @return JavaScript typed array containing a copy of the values.
 */
fun FloatArray.toJsFloats(): JsAny {
    val data = floats(size)
    for (i in indices) {
        setFloat(data, i, this[i])
    }
    return data
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun floats(size: Int): JsAny = js("new Float32Array(size)")

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun setFloat(data: JsAny, i: Int, value: Float): Unit = js("{ data[i] = value; }")
