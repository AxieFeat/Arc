package arc.renderer

import arc.graphics.GraphicsBuffer
import arc.graphics.RenderContext
import arc.graphics.RenderTarget
import arc.graphics.StorageImage

class PassScope internal constructor(
    val context: RenderContext,
    val frame: RenderFrame,
    private val pass: GraphPass,
    private val plan: GraphPlan,
) {

    /** Borrow the render target declared as an input of this pass. */
    operator fun get(input: String): RenderTarget {
        require(input in pass.reads) { "Undeclared input $input" }
        return checkNotNull(plan.resources[input]) { "Cannot sample $input as a texture" }
    }

    /**
     * Borrow an imported graphics buffer declared as an input or the output of this pass.
     * The graph orders access but never closes the imported resource.
     *
     * @param name Resource name from the graph.
     * @return The original imported buffer.
     * @throws IllegalArgumentException If the resource was not declared or is not a buffer.
     */
    fun buffer(name: String): GraphicsBuffer = imported(name, "buffer")

    /**
     * Borrow an imported storage image declared as an input or the output of this pass.
     * The graph orders access but never closes the imported resource.
     *
     * @param name Resource name from the graph.
     * @return The original imported image.
     * @throws IllegalArgumentException If the resource was not declared or is not a storage image.
     */
    fun image(name: String): StorageImage = imported(name, "storage image")

    private inline fun <reified T : Any> imported(name: String, kind: String): T {
        require(name == pass.output || name in pass.reads) { "${pass.name}: undeclared resource $name" }
        return requireNotNull(plan.external[name] as? T) { "${pass.name}: $name is not an imported $kind" }
    }
}
