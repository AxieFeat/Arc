@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.graphics

@Suppress("MagicNumber") // Attribute indices match the canvas shader inputs.
class BrowserRenderer(
    override val driver: String,
    commands: CanvasCommands,
    program: CanvasProgram
) : CanvasRenderer {

    private val vertices = program.vertices.size / 4
    private val capacity = program.instanceCount
    private var owned: CanvasCommands? = commands

    private val current get() = checkNotNull(owned) { "Canvas renderer is closed" }

    override fun begin() {
        current.begin()
    }

    override fun triangles(first: Int, count: Int, instances: Int, constants: FloatArray) {
        val commands = current
        require(first >= 0 && count >= 0 && first <= vertices - count && instances in 0..capacity && constants.size == 4)
        commands.draw(first, count, instances, constants[0], constants[1], constants[2], constants[3])
    }

    override fun end() {
        current.end()
    }

    override fun close() {
        val commands = owned ?: return
        owned = null
        commands.close()
    }
}
