package arc.samples

import arc.graphics.Attachment
import arc.graphics.CubeMapFace
import arc.graphics.PixelFormat
import arc.graphics.RenderTexture
import arc.graphics.TextureCapabilities
import arc.graphics.TextureDescription
import arc.graphics.cubeFace
import arc.renderer.Fullscreen

internal fun GeometrySample.attachments() {
    AttachmentsFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class AttachmentsFixture(private val sample: GeometrySample) {

    private val profile = sample.device.capabilities.textures
    private val request = Attachment(128, 128, format = PixelFormat.RGBA16F, colors = 2)
    private val fallback = request.supportedBy(TextureCapabilities(targets = true))

    init {
        check(fallback == Attachment(128, 128))
    }

    private val config = request.supportedBy(profile)
    private val views = sample.own(RenderTexture(sample.device, TextureDescription(config, levels = 2, layers = 2, cube = true)))
    private val target = views.cubeFace(CubeMapFace.NEGATIVE_Y, mip = 1, layer = 1)

    init {
        check(target.width == 64 && target !== views.cubeFace(CubeMapFace.POSITIVE_Z, mip = 1, layer = 1))
    }

    private val fullscreen = sample.own(Fullscreen(sample.context, sample.embedded))
    private val msaa = Attachment(128, 128, samples = 4).supportedBy(profile)
    private val resolved = sample.own(sample.device.createRenderTarget(msaa))
    private val cube = sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] })
    private val texture = sample.own(sample.device.createRgbaTexture(2, 3, ControlFrame(0).texture()))
    private val shader = sample.shader(CUBE_VERTEX, CUBE_FRAGMENT)
    private val fragment = if (config.colors > 1) {
        COMPOSITE.replace("out vec4 result;", "layout(location=0) out vec4 result;\nlayout(location=1) out vec4 mask;")
            .replace("result = uv.x", "mask = vec4(vec3(step(depth, 0.99)), 1.0);\nresult = uv.x")
    } else COMPOSITE

    fun verify() {
        val before = frame("small", false)
        target.resize(128, 128)
        val normal = frame("resized", false)
        check(normal.pixels.contentEquals(frame("exception", true).pixels))
        for (image in listOf(before, normal)) {
            check(image.argb(image.width / 2, image.height / 2) == -1)
            check(image.argb(1, 1) == 0xff000000.toInt())
            check(image.argb(image.width * 3 / 4, image.height / 2) != 0xff000000.toInt())
        }
        if (config.colors > 1) {
            val mask = sample.render("mask") { fullscreen.draw(Fullscreen.COPY, target.colorTexture(1)) }
            check(mask.argb(sample.width / 4, sample.height / 2) == -1 && mask.argb(1, 1) == 0xff000000.toInt())
        }
        sample.report["targets"] = "$config, resolve=$msaa"
    }

    private fun frame(name: String, failure: Boolean) = sample.render(name) {
        sample.context.beginScopedPass(setOf(0)).use {
            sample.context.bindTarget(resolved)
            sample.context.setViewport(0, 0, resolved.width, resolved.height)
            sample.context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            check(runCatching { sample.context.bindTexture(resolved.colorTexture) }.isFailure)
            sample.context.enableDepthTest()
            shader.bind()
            shader.setUniform("angle", 0.6f)
            shader.setUniform("aspect", 1f)
            shader.setUniform("image", 0)
            sample.context.bindTexture(texture)
            sample.context.drawer.draw(cube)
            shader.unbind()
        }
        try {
            sample.context.beginScopedPass(setOf(0, 1)).use {
                sample.context.bindTarget(target)
                sample.context.setViewport(0, 0, target.width, target.height)
                sample.context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                fullscreen.draw(fragment, resolved.colorTexture, checkNotNull(resolved.depthTexture))
                if (failure) throw InterruptedPass()
            }
        } catch (_: InterruptedPass) {
            check(failure)
        }
        fullscreen.draw(RETICLE, target.colorTexture)
    }
}

private const val COMPOSITE = """
    #version 410
    uniform sampler2D source0;
    uniform sampler2D source1;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec2 p = vec2(fract(uv.x * 2.0), uv.y);
        float depth = texture(source1, p).r;
        result = uv.x < 0.5 ? texture(source0, p) : vec4(vec3(1.0 - depth), 1.0);
    }
"""

internal const val RETICLE = """
    #version 410
    uniform sampler2D source0;
    in vec2 uv;
    out vec4 result;

    void main() {
        vec2 d = abs(uv - 0.5);
        result = min(d.x, d.y) < 0.006 && max(d.x, d.y) < 0.04 ? vec4(1.0) : texture(source0, uv);
    }
"""
