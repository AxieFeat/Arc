package arc.samples

import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.vertex.Mesh
import arc.lighting.Directional
import arc.lighting.ForwardMaterial
import arc.lighting.Lighting
import arc.lighting.PbrMaterial
import arc.lighting.lighting
import arc.postprocessing.Effect
import arc.postprocessing.Environment
import arc.postprocessing.LightProbe
import arc.postprocessing.PostProcessing
import arc.postprocessing.ReflectionProbe
import arc.renderer.Fullscreen
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

internal fun GeometrySample.effects() {
    EffectsFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class EffectsFixture(private val sample: GeometrySample) {

    private val fullscreen = sample.own(Fullscreen(sample.context, sample.embedded))
    private val pass = sample.own(ForwardMaterial(sample.context, sample.embedded))
    private val scene = lighting {
        add(Directional(Vector3F(0.5f, 0f, 1f), intensity = 12f))
    }
    private val eye = Vector3F(0f, 0f, -2f)
    private val center = Vector3F(0f, 0f, 0f)
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val grass = PbrMaterial(Vector3F(0.15f, 0.6f, 0.05f))
    private val gold = PbrMaterial(Vector3F(1f, 0.71f, 0.29f), 0.35f, 1f)
    private val sky = sample.own(sample.device.createRgbaTexture(1, 1, byteArrayOf(90, 112, -1, -1)))
    private val reflection = sample.own(sample.device.createRgbaTexture(2, 3, ControlFrame(0).texture()))
    private val baked = sample.own(sample.device.createRgbaTexture(1, 1, byteArrayOf(20, 32, 12, -1)))
    private val env = Environment(sky, ReflectionProbe(reflection, center, 2f), LightProbe(Vector3F(0.1f, 0.2f, 0.3f), center, 2f), baked)
    private val frame = RenderFrame(Matrix4.IDENTITY, sample.width, sample.height)
    private val format = Attachment(sample.width, sample.height, format = PixelFormat.RGBA16F).supportedBy(sample.device.capabilities.textures)

    fun verify() {
        val all = Effect.entries.toSet()
        val result = capture("all", all)
        for (effect in all) {
            val disabled = capture("without-$effect", all - effect)
            val changed = !result.contentEquals(disabled)
            val hdrOnly = effect == Effect.ACES || effect == Effect.BLOOM
            if (!hdrOnly || format.format == PixelFormat.RGBA16F) check(changed) { "Missing $effect output" }
            sample.report["changed-$effect"] = changed.toString()
        }
        capture("ldr", all, Attachment(sample.width, sample.height))
        // The front face reflects towards the camera, so an SSR miss must retain the sky.
        val black = sample.own(sample.device.createRgbaTexture(1, 1, byteArrayOf(0, 0, 0, -1)))
        val distant = Vector3F(10f, 10f, 10f)
        val background = env.copy(reflection = env.reflection.copy(center = distant), light = env.light.copy(center = distant), baked = black)
        val unlit = lighting {}
        val linear = capture("sky", setOf(Effect.SSR), environment = background, lights = unlit)
        val gamma = capture("srgb", setOf(Effect.SSR, Effect.GAMMA), environment = background, lights = unlit)
        val offset = (sample.width * (sample.height / 2) + sample.width * 3 / 5) * 4
        val radiance = intArrayOf(90, 112, 255)
        val base = floatArrayOf(1f, 0.71f, 0.29f)
        for (channel in 0..2) {
            val expected = 0.025f * base[channel] + 0.16f * radiance[channel] / 255f
            val srgb = 1.055f * expected.pow(1f / 2.4f) - 0.055f
            check(abs((linear[offset + channel].toInt() and 255) - (expected * 255f).roundToInt()) <= 2)
            check(abs((gamma[offset + channel].toInt() and 255) - (srgb * 255f).roundToInt()) <= 3)
        }
        sample.report["format"] = format.toString()
    }

    private fun capture(
        name: String,
        effects: Set<Effect>,
        spec: Attachment = format,
        environment: Environment = env,
        lights: Lighting = scene
    ): ByteArray {
        val graph = RenderGraph(sample.context) {
            import("screen")
            transient("color", spec)
            pass("forward", emptySet(), "color") {
                sample.context.clearTarget(0.1f, 0.15f, 0.22f, 1f, depth = true)
                pass.render(lights, frame.camera, eye) {
                    draw(cube, grass, Matrix4.fromRows(
                        1.7f, 0f, 0f, 0f,
                        0f, 1.7f, 0f, 0f,
                        0.9f, 0f, 0.2f, 0.25f,
                        0f, 0f, 0f, 1f
                    ))
                    draw(cube, gold, Matrix4.IDENTITY.translated(0.2f, 0f, -0.5f).scaled(0.7f, 0.7f, 0.4f))
                }
            }
        }
        graph.use {
            graph.install(PostProcessing(fullscreen, spec, environment, effects))
            graph.compose {
                val input = color
                pass("ui", setOf(input), "screen") { fullscreen.draw(RETICLE, get(input).colorTexture) }
            }
            val image = sample.render(name) { graph.execute(frame) }
            sample.report["$name-bytes"] = graph.temporaryBytes.toString()
            if (spec.format == PixelFormat.RGBA8) check("bloom" !in graph.dump && "aces" !in graph.dump)
            check(image.argb(sample.width / 2, sample.height / 2) == -1)
            return image.pixels
        }
    }
}
