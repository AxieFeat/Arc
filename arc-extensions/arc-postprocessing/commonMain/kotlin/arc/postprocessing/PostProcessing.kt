package arc.postprocessing

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.renderer.Fullscreen
import arc.renderer.RenderFeature
import arc.renderer.RenderGraphBuilder
import kotlin.jvm.JvmOverloads

/**
 * Composes linear scene lighting, HDR effects and optional display encoding in the render graph.
 * Adjacent color transforms can execute together; other passes may still read the named `aces` or `fxaa` output.
 * At clear-depth silhouettes and viewport boundaries, screen-space normals use neighboring covered texels.
 *
 * @param screen Borrowed fullscreen renderer, owned by the caller.
 * @param scene Attachment supplying the input color and sampleable scene depth.
 * @param environment Borrowed environment and probe textures for the orthographic screen-space effects.
 * @param effects Enabled effects. Bloom and ACES require an RGBA16F input.
 * @param bloomFilter Full-resolution bloom strategy; the default keeps the original single pass.
 */
class PostProcessing @JvmOverloads constructor(
    private val screen: Fullscreen,
    private val scene: Attachment,
    private val environment: Environment,
    private val effects: Set<Effect>,
    private val bloomFilter: BloomFilter = BloomFilter.DIRECT,
) : RenderFeature {

    override fun setup(graph: RenderGraphBuilder) {
        val depth = graph.color
        // Each fullscreen shader writes one resolved color, even when the scene uses MRT or MSAA.
        val output = scene.copy(depthStencil = false, colors = 1, samples = 1)
        val hdr = scene.format == PixelFormat.RGBA16F

        val environmentShader = if (Effect.SSR in effects) REFLECTION else AMBIENT
        graph.stage(output, "environment", environmentShader, depth, probes = true)
        if (Effect.SSAO in effects) graph.stage(output, "ssao", SSAO, depth)
        if (Effect.GTAO in effects) graph.stage(output, "gtao", GTAO, depth)
        if (hdr && Effect.BLOOM in effects) graph.bloom(output)
        graph.finishColor(output, hdr)
    }

    private fun RenderGraphBuilder.bloom(output: Attachment) {
        if (bloomFilter == BloomFilter.DIRECT) {
            stage(output, BLOOM_OUTPUT, BLOOM)
            return
        }

        val sceneColor = color
        stage(output, "bloom-horizontal", BLOOM_HORIZONTAL)
        val horizontal = color
        val vertical = shader(BLOOM_VERTICAL, depth = false, probes = false, secondColor = true)
        transient(BLOOM_OUTPUT, output)
        pass(BLOOM_OUTPUT, setOf(sceneColor, horizontal), BLOOM_OUTPUT, textureUnits = setOf(0, 1)) {
            screen.draw(vertical, get(sceneColor).colorTexture, get(horizontal).colorTexture)
        }
        color = BLOOM_OUTPUT
    }

    private fun RenderGraphBuilder.finishColor(linear: Attachment, hdr: Boolean) {
        val display = linear.copy(format = PixelFormat.RGBA8)
        val fxaa = Effect.FXAA in effects
        val gamma = Effect.GAMMA in effects
        var encodeInput = color
        var encodeBody = GAMMA
        if (hdr && Effect.ACES in effects) {
            // FXAA needs neighboring tone-mapped texels. Keep them linear at half precision until encoding.
            stage(if (fxaa && gamma) linear else display, "aces", ACES)
            encodeBody = ACES + GAMMA
        }
        if (fxaa) {
            encodeInput = color
            stage(display, "fxaa", FXAA)
            encodeBody = FXAA + GAMMA
        }
        if (gamma) {
            // Fuse the preceding transform with sRGB encoding. Its named standalone output stays
            // available to other graph readers, but is culled unless one of them requests it.
            color = encodeInput
            stage(display, "gamma", encodeBody)
        }
    }

    private fun RenderGraphBuilder.stage(
        output: Attachment,
        name: String,
        body: String,
        depth: String? = null,
        probes: Boolean = false
    ) {
        val input = color
        val dependencies = if (depth != null) setOf(input, depth) else setOf(input)
        val fragment = shader(body, depth != null, probes)
        transient(name, output)
        val units = when {
            probes -> setOf(0, 1, 2, 3, 4)
            depth != null -> setOf(0, 1)
            else -> setOf(0)
        }
        pass(name, dependencies, name, textureUnits = units) {
            val color = get(input).colorTexture
            if (probes) {
                val probe = environment.reflection
                val light = environment.light
                screen.draw(
                    fragment, color, checkNotNull(get(checkNotNull(depth)).depthTexture),
                    environment.sky, probe.radiance, environment.baked
                ) {
                    setUniform("probeCenter", probe.center)
                    setUniform("probeRadius", probe.radius)
                    setUniform("lightCenter", light.center)
                    setUniform("lightRadius", light.radius)
                    setUniform("irradiance", light.irradiance)
                }
            } else if (depth != null) {
                screen.draw(fragment, color, checkNotNull(get(depth).depthTexture))
            } else {
                screen.draw(fragment, color)
            }
        }
        color = name
    }
}

private const val BLOOM_OUTPUT = "bloom"
