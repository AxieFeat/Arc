package arc.demo

import arc.Application
import arc.graphics.Attachment
import arc.graphics.RenderTarget
import arc.renderer.Fullscreen
import arc.texture.Texture
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Render only the world at the selected scale. The overlay always uses the drawable's native pixel grid.
 */
class SceneOutput internal constructor(private val app: Application, embedded: Boolean) : AutoCloseable {

    private val context = app.renderContext
    private val device = context.device
    private val screen = lazy { Fullscreen(context, embedded) }
    private var target: RenderTarget? = null
    private var description: Attachment? = null

    var percent = 100
        internal set
    var pixelBudget = 16_777_216
    var width = 1
        private set
    var height = 1
        private set
    var aspect = 1f
        private set
    val scaled get() = width != app.window.metrics.framebufferWidth || height != app.window.metrics.framebufferHeight

    internal fun resize() {
        val metrics = app.window.metrics
        val w = metrics.framebufferWidth.coerceAtLeast(1)
        val h = metrics.framebufferHeight.coerceAtLeast(1)
        val limit = context.capabilities.maxTextureDimension ?: Int.MAX_VALUE
        val factor = minOf(percent / 100.0, limit.toDouble() / maxOf(w, h), sqrt(pixelBudget.toDouble() / w / h))
        width = (w * factor).roundToInt().coerceIn(1, limit)
        height = (h * factor).roundToInt().coerceIn(1, minOf(limit, pixelBudget / width))
        aspect = w.toFloat() / h
    }

    fun render(draw: () -> Unit) {
        val samples = if (percent > 100 || width * height > 4_194_304) 1 else 4
        val spec = Attachment(width, height, samples = samples).supportedBy(device.capabilities.textures)
        if (!scaled && spec.samples == 1) {
            releaseTarget()
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            draw()
            return
        }

        if (description != spec) {
            releaseTarget()
            target = device.createRenderTarget(spec)
            description = spec
        }

        val current = checkNotNull(target)
        context.beginScopedPass(emptySet()).use {
            context.bindTarget(current)
            context.setViewport(0, 0, width, height)
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            draw()
        }

        present(current.colorTexture)
    }

    fun present(texture: Texture) {
        screen.value.draw(if (scaled) FILTER else Fullscreen.COPY, texture)
    }

    private fun releaseTarget() {
        target?.cleanup()
        target = null
        description = null
    }

    override fun close() {
        releaseTarget()
        if (screen.isInitialized()) screen.value.close()
    }

    companion object {

        private const val FILTER = """
            #version 410
            uniform sampler2D source0;
            in vec2 uv;
            out vec4 result;

            void main() {
                ivec2 size = textureSize(source0,0);
                vec2 p = uv * vec2(size) - .5;
                ivec2 lo = clamp(ivec2(floor(p)),ivec2(0),size-1);
                ivec2 hi = clamp(ivec2(floor(p))+1,ivec2(0),size-1);
                vec2 w = fract(p);
                vec4 a = mix(texelFetch(source0,lo,0),texelFetch(source0,ivec2(hi.x,lo.y),0),w.x);
                vec4 b = mix(texelFetch(source0,ivec2(lo.x,hi.y),0),texelFetch(source0,hi,0),w.x);
                result = mix(a,b,w.y);
            }
        """
    }
}
