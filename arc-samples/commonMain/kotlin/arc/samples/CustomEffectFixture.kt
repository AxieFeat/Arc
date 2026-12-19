package arc.samples

import arc.graphics.Attachment
import arc.graphics.RenderTarget
import arc.renderer.ForwardRenderer
import arc.renderer.Fullscreen
import arc.renderer.Material
import arc.renderer.RenderFeature
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.renderer.RenderGraphBuilder
import arc.graphics.vertex.Mesh
import korlibs.math.geom.Matrix4

internal fun GeometrySample.customEffect() {
    CustomEffectFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class CustomEffectFixture(private val sample: GeometrySample) {

    private val spec = Attachment(sample.width, sample.height)
    private val screen = sample.own(Fullscreen(sample.context, sample.embedded))
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val material = sample.own(Material.unlit(sample.device.createRgbaTexture(2, 3, ControlFrame(0).texture()), ownsTexture = true))
    private val renderer = sample.own(ForwardRenderer(sample.context, sample.embedded))
    private val frame = RenderFrame(Matrix4.IDENTITY, sample.width, sample.height)
    private val feature = object : RenderFeature {

        override fun setup(graph: RenderGraphBuilder) {
            graph.transient(NEGATIVE, spec)
            graph.pass(INVERT_PASS, setOf(graph.color), NEGATIVE) { screen.draw(INVERT, get(COLOR).colorTexture) }
            graph.color = NEGATIVE
        }
    }

    fun verify() {
        val graph = sample.own(RenderGraph(sample.context) {
            import(SCREEN)
            transient(DEPTH, spec)
            transient(COLOR, spec)
            transient("unused", spec)
            pass("dead", emptySet(), "unused") { error("Unreachable pass") }
            pass("prepass", emptySet(), DEPTH) { scene(this.frame.camera) }
            pass("shade", setOf(DEPTH), COLOR) {
                screen.draw(SHADE, get(DEPTH).colorTexture, checkNotNull(get(DEPTH).depthTexture))
            }
        })
        graph.install(feature)
        graph.compose {
            val final = color
            pass("ui", setOf(final), SCREEN) { screen.draw(RETICLE, get(final).colorTexture) }
        }

        val image = sample.render("graph") { graph.execute(frame) }
        check("dead" !in graph.dump && INVERT_PASS in graph.dump)
        check(graph.temporaryBytes == sample.width.toLong() * sample.height * 16)
        sample.report["enabledGraph"] = graph.dump
        sample.render("move") { graph.execute(frame.copy(camera = Matrix4.IDENTITY.translated(0.1f, 0f, 0f))) }
        check(graph.compilations == 1)
        graph.enable(feature, false)
        val disabled = sample.render("disabled") { graph.execute(frame) }
        check(INVERT_PASS !in graph.dump && !disabled.pixels.contentEquals(image.pixels))
        sample.report["disabledGraph"] = graph.dump

        val a = sample.own(sample.device.createRenderTarget(spec))
        val b = sample.own(sample.device.createRenderTarget(spec))

        val expected = sample.render("manual") {
            manual(a) { scene(frame.camera) }
            manual(b) { screen.draw(SHADE, a.colorTexture, checkNotNull(a.depthTexture)) }
            manual(a) { screen.draw(INVERT, b.colorTexture) }
            screen.draw(RETICLE, a.colorTexture)
        }
        check(image.pixels.contentEquals(expected.pixels))
    }

    private fun scene(camera: Matrix4) {
        sample.context.clearTarget(0f, 0f, 0f, 1f, depth = true)
        renderer.render(camera) { draw(cube, material) }
    }

    private fun manual(target: RenderTarget, draw: () -> Unit) {
        sample.context.beginScopedPass().use {
            sample.context.bindTarget(target)
            draw()
        }
    }
}

private const val INVERT_PASS = "invert"

private const val NEGATIVE = "negative"

private const val COLOR = "color"

private const val DEPTH = "depth"

private const val SCREEN = "screen"

private const val INVERT = """
    #version 410
    uniform sampler2D source0;
    in vec2 uv;
    out vec4 result;

    void main() {
        result = vec4(1.0 - texture(source0, uv).rgb, 1.0);
    }
"""

private const val SHADE = """
    #version 410
    uniform sampler2D source0;
    uniform sampler2D source1;
    in vec2 uv;
    out vec4 result;

    void main() {
        result = vec4(texture(source0, uv).rgb * (1.0 - texture(source1, uv).r), 1.0);
    }
"""
