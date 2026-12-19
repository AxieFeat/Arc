@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

/**
 * The vertex stream has four floats per vertex. Per-instance colors use RGBA8.
 */
class CanvasProgram(
    val vertices: FloatArray,
    val colors: IntArray,
    val image: JsAny,
    val vertex: String,
    val fragment: String,
    val compute: String? = null
) {

    init {
        require(vertices.isNotEmpty() && vertices.size % 4 == 0 && colors.isNotEmpty())
    }

    fun packedColors(): JsAny {
        val data = integers(colors.size)
        for (i in colors.indices) {
            setInt(data, i, colors[i])
        }
        return data
    }
}

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun integers(size: Int): JsAny = js("new Uint32Array(size)")

@Suppress("UnusedParameter") // JavaScript reads the parameters by name inside the js expression.
private fun setInt(data: JsAny, i: Int, value: Int): Unit = js("{ data[i] = value; }")
