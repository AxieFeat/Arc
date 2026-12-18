package arc.samples

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.RenderTexture
import arc.graphics.Subresource
import arc.graphics.TextureCapabilities
import arc.graphics.TextureDescription
import arc.renderer.Fullscreen

@Suppress("MagicNumber")
internal fun GeometrySample.attachments() {
    val profile = device.capabilities.textures
    val request = Attachment(128, 128, format = PixelFormat.RGBA16F, colors = 2)
    val fallback = request.supportedBy(TextureCapabilities(targets = true))
    check(fallback == Attachment(128, 128))
    val config = request.supportedBy(profile)
    val views = own(RenderTexture(device, TextureDescription(config, levels = 2, layers = 2, cube = true)))
    val target = views[Subresource(1, 1, 3)]
    check(target.width == 64 && target !== views[Subresource(1, 1, 4)])
    val fullscreen = own(Fullscreen(context, embedded))
    val msaa = Attachment(128, 128, samples = 4).supportedBy(profile)
    val resolved = own(device.createRenderTarget(msaa))
    val cube = cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] })
    val texture = own(device.createRgbaTexture(2, 3, ControlFrame(0).texture()))
    val shader = shader(CUBE_VERTEX, CUBE_FRAGMENT)
    val fragment = if (config.colors > 1) {
        COMPOSITE.replace("out vec4 result;", "layout(location=0) out vec4 result;\nlayout(location=1) out vec4 mask;")
            .replace("result = uv.x", "mask = vec4(vec3(step(depth, 0.99)), 1.0);\nresult = uv.x")
    } else COMPOSITE

    fun frame(name: String, failure: Boolean) = render(name) {
        context.beginScopedPass(setOf(0)).use {
            context.bindTarget(resolved)
            context.setViewport(0, 0, resolved.width, resolved.height)
            context.clearTarget(0f, 0f, 0f, 1f, depth = true)
            check(runCatching { context.bindTexture(resolved.colorTexture) }.isFailure)
            context.enableDepthTest()
            shader.bind()
            shader.setUniform("angle", 0.6f)
            shader.setUniform("aspect", 1f)
            shader.setUniform("image", 0)
            context.bindTexture(texture)
            context.drawer.draw(cube)
            shader.unbind()
        }
        try {
            context.beginScopedPass(setOf(0, 1)).use {
                context.bindTarget(target)
                context.setViewport(0, 0, target.width, target.height)
                context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                fullscreen.draw(fragment, resolved.colorTexture, checkNotNull(resolved.depthTexture))
                if (failure) throw InterruptedPass()
            }
        } catch (_: InterruptedPass) {
            check(failure)
        }
        fullscreen.draw(RETICLE, target.colorTexture)
    }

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
        val mask = render("mask") { fullscreen.draw(Fullscreen.COPY, target.colorTexture(1)) }
        check(mask.argb(width / 4, height / 2) == -1 && mask.argb(1, 1) == 0xff000000.toInt())
    }
    report["targets"] = "$config, resolve=$msaa"
}

private class InterruptedPass : Exception()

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
