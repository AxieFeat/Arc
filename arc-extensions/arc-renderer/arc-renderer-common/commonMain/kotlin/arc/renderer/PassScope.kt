package arc.renderer

import arc.graphics.RenderContext
import arc.graphics.RenderTarget

class PassScope internal constructor(
    val context: RenderContext,
    val frame: RenderFrame,
    private val inputs: Set<String>,
    private val targets: Map<String, RenderTarget?>
) {

    operator fun get(input: String): RenderTarget {
        require(input in inputs) { "Undeclared input $input" }
        return checkNotNull(targets[input]) { "Cannot sample $input as a texture" }
    }
}
