package arc.shader

import arc.graphics.DrawerMode
import arc.graphics.RenderContext
import arc.graphics.TextureSampling
import arc.graphics.buildArrayAndClose
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement

/**
 * Legacy facade backed by the scoped target contract. render composites without clearing the destination.
 */
class SimpleFrameBuffer(
    private val context: RenderContext,
    width: Int,
    height: Int,
    override val isUseDepth: Boolean
) : FrameBuffer {

    private val target = context.createRenderTarget(width, height, isUseDepth)
    private val sampler = lazy { context.createSampler(TextureSampling.LINEAR) }
    private val geometry = lazy {
        val format = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.UV).build()
        context.drawer.begin(DrawerMode.TRIANGLES, format, QUAD_WORDS).buildArrayAndClose {
            addVertex(-1f, 1f, 0f).setTexture(0f, 1f)
            addVertex(-1f, -1f, 0f).setTexture(0f, 0f)
            addVertex(1f, -1f, 0f).setTexture(1f, 0f)
            addVertex(-1f, 1f, 0f).setTexture(0f, 1f)
            addVertex(1f, -1f, 0f).setTexture(1f, 0f)
            addVertex(1f, 1f, 0f).setTexture(1f, 1f)
        }
    }
    private var closed = false
    override val width get() = target.width
    override val height get() = target.height
    override val textureWidth get() = target.width
    override val textureHeight get() = target.height

    override fun bind(viewport: Boolean) {
        checkOpen()
        context.bindTarget(target)
        if (viewport) context.setViewport(0, 0, width, height)
    }

    override fun unbind() {
        checkOpen()
        context.bindTarget(null)
    }

    override fun bindTexture() {
        checkOpen()
        context.bindTexture(target.colorTexture)
    }

    override fun unbindTexture() {
        checkOpen()
        target.colorTexture.unbind()
    }

    override fun setColor(red: Float, green: Float, blue: Float, alpha: Float) {
        checkOpen()
        context.clearColor(red, green, blue, alpha)
    }

    override fun render(width: Int, height: Int) {
        checkOpen()
        require(width >= 0 && height >= 0)
        if (width == 0 || height == 0) return
        context.beginScopedPass(FRAME_TEXTURE_UNITS).use {
            context.bindTarget(null)
            context.setViewport(0, 0, width, height)
            context.bindTexture(target.colorTexture)
            context.bindSampler(sampler.value)
            context.drawer.draw(geometry.value)
        }
    }

    override fun resize(width: Int, height: Int): Boolean {
        checkOpen()
        return target.resize(width, height)
    }

    override fun clear() {
        checkOpen()
        context.clear(depth = isUseDepth)
    }

    override fun cleanup() {
        if (closed) return
        closed = true
        AutoCloseable { target.cleanup() }.use {
            AutoCloseable { if (sampler.isInitialized()) sampler.value.cleanup() }.use {
                if (geometry.isInitialized()) geometry.value.cleanup()
            }
        }
    }

    private fun checkOpen() {
        check(!closed) { "Framebuffer is closed" }
        check(context.resourceGeneration == target.resourceGeneration) { "Framebuffer belongs to a stale or missing context" }
    }

    class Factory(private val context: () -> RenderContext) : FrameBuffer.Factory {

        override fun create(width: Int, height: Int, useDepth: Boolean): FrameBuffer {
            return SimpleFrameBuffer(context(), width, height, useDepth)
        }
    }
}

// Six POSITION + UV vertices; DrawBuffer capacity is measured in four-byte words.
private const val QUAD_WORDS = 30
private val FRAME_TEXTURE_UNITS = setOf(0)
