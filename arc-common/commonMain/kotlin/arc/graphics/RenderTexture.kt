package arc.graphics

/**
 * Independent views also work on drivers without layered rendering. Allocate only touched views.
 */
class RenderTexture(private val device: GraphicsDevice, val description: TextureDescription) : AutoCloseable {

    private val targets = mutableMapOf<Subresource, RenderTarget>()
    private var closed = false

    operator fun get(view: Subresource): RenderTarget {
        check(!closed)
        return targets.getOrPut(view) { device.createRenderTarget(description.view(view)) }
    }

    override fun close() {
        targets.values.forEach { it.cleanup() }
        targets.clear()
        closed = true
    }
}
