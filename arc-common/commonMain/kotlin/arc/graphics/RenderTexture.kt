package arc.graphics

import arc.DriverLifetime

/**
 * Independent views also work on drivers without layered rendering. Allocate only touched views.
 */
class RenderTexture(private val device: GraphicsDevice, val description: TextureDescription) : AutoCloseable {

    private val targets = mutableMapOf<Subresource, RenderTarget>()
    private val lifetime = DriverLifetime()
    private var closed = false

    operator fun get(view: Subresource): RenderTarget {
        check(!closed) { "Render texture is closed" }
        return targets.getOrPut(view) {
            device.createRenderTarget(description.view(view)).also { target -> lifetime.defer { target.cleanup() } }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        targets.clear()
        lifetime.close()
    }
}
