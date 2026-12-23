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
 * Pack the float32 words into an independent JavaScript Float32Array, preserving their raw bits.
 * No returned view aliases Kotlin arrays or temporary Wasm linear memory.
 *
 * @return JavaScript typed array containing a copy of the values.
 */
fun FloatArray.toJsFloats(): JsAny = toCanvasFloatWords()
