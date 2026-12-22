package arc.renderer

import arc.graphics.Attachment
import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage
import arc.graphics.RenderTarget

class RenderGraphBuilder {

    var color = "color"

    private val names = mutableSetOf<String>()
    internal val passes = mutableListOf<GraphPass>()
    internal val imports = mutableMapOf<String, RenderTarget?>()
    internal val external = mutableMapOf<String, Any>()
    internal val descriptions = mutableMapOf<String, Attachment>()

    fun import(name: String, target: RenderTarget? = null) {
        require(name !in imports && name !in descriptions) { "Duplicate resource $name" }
        imports[name] = target
    }

    fun import(name: String, buffer: GraphicsBuffer) {
        import(name)
        external[name] = buffer
    }

    fun import(name: String, image: StorageImage) {
        import(name)
        external[name] = image
    }

    fun transient(name: String, description: Attachment) {
        require(name !in imports && name !in descriptions) { "Duplicate resource $name" }
        descriptions[name] = description
    }

    /**
     * Declare a pass and conservatively preserve all texture units it may change.
     *
     * @param name Unique pass name used in diagnostics.
     * @param reads Names of inputs, ordered by the iteration order of this set.
     * @param output Imported or transient resource produced by the pass.
     * @param execute Commands recorded after all producers have run.
     */
    fun pass(name: String, reads: Set<String>, output: String, execute: PassScope.() -> Unit) {
        addPass(name, reads, output, null, execute)
    }

    /**
     * Declare the texture units this pass may modify, for drivers that can capture less state.
     * Include units used by callbacks and include zero for a texture bound without an explicit unit.
     * An empty set means this pass does not modify texture units.
     *
     * @param name Unique pass name.
     * @param reads Names of inputs.
     * @param output Resource produced by the pass.
     * @param textureUnits Nonnegative texture unit indices; copied when declaring the pass.
     * @param execute Commands recorded after all producers have run.
     */
    fun pass(name: String, reads: Set<String>, output: String, textureUnits: Set<Int>, execute: PassScope.() -> Unit) {
        require(textureUnits.all { it >= 0 }) { "$name: negative texture unit" }
        addPass(name, reads, output, textureUnits.toSet(), execute)
    }

    private fun addPass(name: String, reads: Set<String>, output: String, textureUnits: Set<Int>?, execute: PassScope.() -> Unit) {
        require(names.add(name)) { "Duplicate pass $name" }
        passes.add(GraphPass(name, reads.toSet(), output, textureUnits, execute))
    }

    fun order(): List<String> = compile().map { it.name }

    internal fun compile(): List<GraphPass> {
        val writers = mutableMapOf<String, GraphPass>()
        for (pass in passes) {
            require(pass.output in descriptions || pass.output in imports) { "${pass.name}: unknown output ${pass.output}" }
            val other = writers.put(pass.output, pass)
            require(other == null) { "${pass.output}: writers ${other?.name} and ${pass.name}" }
        }

        val order = GraphOrder(writers, imports.keys)
        for (pass in passes) {
            if (pass.output in imports) order.visit(pass)
        }
        val reachable = order.sorted.size

        // Validate disconnected passes as well, but leave them out of the execution order.
        passes.forEach(order::visit)

        return order.sorted.take(reachable)
    }
}
