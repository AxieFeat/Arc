package arc.postprocessing

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.renderer.Fullscreen
import arc.renderer.RenderFeature
import arc.renderer.RenderGraphBuilder

class PostProcessing(
    private val screen: Fullscreen,
    private val scene: Attachment,
    private val environment: Environment,
    private val effects: Set<Effect>
) : RenderFeature {

    override fun setup(graph: RenderGraphBuilder) {
        val depth = graph.color
        var output = scene.copy(depthStencil = false)
        val hdr = scene.format == PixelFormat.RGBA16F

        val environmentShader = if (Effect.SSR in effects) REFLECTION else AMBIENT
        graph.stage(output, "environment", environmentShader, depth, probes = true)
        if (Effect.SSAO in effects) graph.stage(output, "ssao", SSAO, depth)
        if (Effect.GTAO in effects) graph.stage(output, "gtao", GTAO, depth)
        if (hdr && Effect.BLOOM in effects) graph.stage(output, "bloom", BLOOM)
        output = output.copy(format = PixelFormat.RGBA8)
        if (hdr && Effect.ACES in effects) graph.stage(output, "aces", ACES)
        if (Effect.FXAA in effects) graph.stage(output, "fxaa", FXAA)
        if (Effect.GAMMA in effects) graph.stage(output, "gamma", GAMMA)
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
