@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

@Suppress("MagicNumber") // Attribute indices match the canvas shader inputs.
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
