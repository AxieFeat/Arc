@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

/** The vertex stream has four floats per vertex. Per-instance colors use RGBA8. */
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
        for (i in colors.indices) setInt(data, i, colors[i])
        return data
    }
}

@Suppress("UnusedParameter")
private fun integers(size: Int): JsAny = js("new Uint32Array(size)")

@Suppress("UnusedParameter")
private fun setInt(data: JsAny, i: Int, value: Int): Unit = js("{ data[i] = value; }")

/** JavaScript implementation owns its GPU objects, including partially constructed resources. */
external interface CanvasCommands : JsAny {

    fun begin()

    @Suppress("LongParameterList")
    fun draw(first: Int, count: Int, instances: Int, x: Float, y: Float, z: Float, w: Float)

    fun end()

    fun close()
}

@Suppress("MagicNumber")
class BrowserRenderer(
    override val driver: String,
    private val commands: CanvasCommands,
    program: CanvasProgram
) : CanvasRenderer {

    private val vertices = program.vertices.size / 4
    private val capacity = program.colors.size
    private var active = true

    override fun begin() {
        check(active)
        commands.begin()
    }

    override fun triangles(first: Int, count: Int, instances: Int, constants: FloatArray) {
        check(active)
        require(first >= 0 && count >= 0 && first <= vertices - count && instances in 0..capacity && constants.size == 4)
        commands.draw(first, count, instances, constants[0], constants[1], constants[2], constants[3])
    }

    override fun end() = commands.end()

    override fun close() {
        if (!active) return
        active = false
        commands.close()
    }
}
