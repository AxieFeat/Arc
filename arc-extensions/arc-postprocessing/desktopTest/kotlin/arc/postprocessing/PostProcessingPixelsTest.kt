package arc.postprocessing

import arc.Application
import arc.ArcObjectProvider
import arc.ArcRuntime
import arc.gl.OpenGL
import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.RenderContext
import arc.renderer.Fullscreen
import arc.renderer.RenderFrame
import arc.renderer.RenderGraph
import arc.window.sdl.SDL
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable
import org.lwjgl.opengl.GL11
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Uses a real GL 4.1 core target. On Mesa, set SDL_VIDEO_DRIVER=offscreen and ARC_TEST_POSTPROCESSING=true. */
@EnabledIfEnvironmentVariable(named = "ARC_TEST_POSTPROCESSING", matches = "true")
@Suppress("MagicNumber") // Known HDR input, sRGB reference bytes and attachment widths.
class PostProcessingPixelsTest {

    @Test
    fun encodesBeforeQuantization() {
        withRenderer {
            val effects = setOf(Effect.ACES, Effect.GAMMA)
            val input = "vec3(-1.0, 0.006, 64.0)"
            val encoded = capture(effects, input)
            encoded.assertPixel(0, 6, 255)
            assertEquals(listOf(SCENE, ENVIRONMENT, "gamma", PRESENT), encoded.passes)
            // HDR scene has three colors and depth, but each fullscreen output carries one color only.
            assertEquals(SIZE * SIZE * (28L + 8 + 4), encoded.bytes)

            val antialiased = capture(effects + Effect.FXAA, input)
            antialiased.assertPixel(0, 6, 255)
            assertEquals(listOf(SCENE, ENVIRONMENT, "aces", "gamma", PRESENT), antialiased.passes)

            val inspected = capture(effects + Effect.FXAA, input, setOf("aces", "fxaa"))
            assertTrue("aces" in inspected.passes && "fxaa" in inspected.passes)
            inspected.assertPixel(0, 6, 255)
        }
    }

    @Test
    fun boundsNonFiniteChannels() {
        withRenderer {
            val input = "vec3(uintBitsToFloat(0x7fc00000u), uintBitsToFloat(0x7f800000u), uintBitsToFloat(0xff800000u))"
            capture(setOf(Effect.ACES, Effect.GAMMA), input).assertPixel(0, 255, 0)
        }
    }

    @Test
    fun matchesFullBloomReference() {
        withRenderer {
            val scene = Attachment(19, 13, format = PixelFormat.RGBA16F)
            val effects = setOf(Effect.BLOOM)
            val linear = Targets(scene, scene.format)
            val source = capture(emptySet(), PATTERN, targets = linear)
            val direct = capture(effects, PATTERN, targets = linear)
            val separated = capture(effects, PATTERN, bloom = BloomFilter.SEPARABLE, targets = linear)
            assertEquals(listOf(SCENE, ENVIRONMENT, "bloom", PRESENT), direct.passes)
            assertEquals(listOf(SCENE, ENVIRONMENT, "bloom-horizontal", "bloom", PRESENT), separated.passes)
            assertEquals(direct.bytes + scene.width * scene.height * 8L, separated.bytes)
            for (index in source.rgba.indices) {
                if (index % 4 != 3) {
                    val expected = source.bloomAt(index)
                    val tolerance = maxOf(0.0001f, abs(expected) * 0.002f)
                    assertEquals(expected, direct.rgba[index], tolerance, "direct channel at index $index")
                    assertEquals(expected, separated.rgba[index], tolerance, "separable channel at index $index")
                }
            }

            val display = effects + setOf(Effect.ACES, Effect.GAMMA)
            val encoded = capture(display, PATTERN, targets = Targets(scene))
            val encodedSeparated = capture(display, PATTERN, bloom = BloomFilter.SEPARABLE, targets = Targets(scene))
            for (index in encoded.rgba.indices) {
                assertEquals(encoded.rgba[index], encodedSeparated.rgba[index], 1.01f / 255f, "display channel at index $index")
            }
        }
    }

    @Test
    fun coversBloomBoundaries() {
        withRenderer {
            val effects = setOf(Effect.BLOOM)
            val input = "vec3(0.5, 1.0, 4.0)"
            val hdr = Attachment(1, 1, format = PixelFormat.RGBA16F)
            val result = capture(effects, input, bloom = BloomFilter.SEPARABLE, targets = Targets(hdr, hdr.format))
            assertEquals(0.5f, result.rgba[0])
            assertEquals(1f, result.rgba[1])
            assertEquals(7f, result.rgba[2])
            val ldr = capture(effects, input, bloom = BloomFilter.SEPARABLE, targets = Targets(hdr.copy(format = PixelFormat.RGBA8)))
            assertEquals(listOf(SCENE, ENVIRONMENT, PRESENT), ldr.passes)
        }
    }

    private fun withRenderer(block: Fixture.() -> Unit) {
        ArcObjectProvider.install()
        ArcObjectProvider.bootstrap()
        ArcRuntime.configure {
            window(SDL)
            graphics(OpenGL)
        }
        val application = Application.find()
        application.init()
        try {
            val context = application.renderContext
            Fullscreen(context).use { screen ->
                context.device.createRgbaTexture(1, 1, byteArrayOf(0, 0, 0, -1)).use { black ->
                    val origin = Vector3F(0f, 0f, 0f)
                    val environment = Environment(black, ReflectionProbe(black, origin, 1f), LightProbe(origin, origin, 1f), black)
                    Fixture(context, screen, environment).block()
                }
            }
        } finally {
            application.close()
        }
    }

    private data class Targets(
        val scene: Attachment = Attachment(SIZE, SIZE, format = PixelFormat.RGBA16F, colors = 3),
        val format: PixelFormat = PixelFormat.RGBA8,
    )

    private class Fixture(private val context: RenderContext, private val screen: Fullscreen, private val environment: Environment) {

        fun capture(
            effects: Set<Effect>,
            input: String,
            inspect: Set<String> = emptySet(),
            bloom: BloomFilter? = null,
            targets: Targets = Targets(),
        ): Capture {
            val source = "#version 410\nout vec4 result;\nvoid main() { result = vec4($input, 1.0); }"
            val (scene, format) = targets
            val output = Attachment(scene.width, scene.height, depthStencil = false, format = format)
            val feature = if (bloom == null) {
                PostProcessing(screen, scene, environment, effects)
            } else {
                PostProcessing(screen, scene, environment, effects, bloom)
            }
            return context.device.createRenderTarget(output).use { target ->
                RenderGraph(context) {
                    import("destination", target)
                    transient("color", scene)
                    pass(SCENE, emptySet(), "color", textureUnits = emptySet()) {
                        context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                        screen.draw(source)
                    }
                }.use { graph ->
                    graph.install(feature)
                    graph.compose {
                        val encoded = color
                        pass(PRESENT, setOf(encoded) + inspect, "destination", textureUnits = setOf(0)) {
                            screen.draw(Fullscreen.COPY, get(encoded).colorTexture)
                        }
                    }
                    graph.execute(RenderFrame(Matrix4.IDENTITY, scene.width, scene.height))
                    val rgba = FloatArray(scene.width * scene.height * 4)
                    context.beginScopedPass(emptySet()).use {
                        context.bindTarget(target)
                        GL11.glReadPixels(0, 0, scene.width, scene.height, GL11.GL_RGBA, GL11.GL_FLOAT, rgba)
                    }
                    Capture(rgba, scene.width, graph.dump.lines().map { it.substringBefore(':') }, graph.temporaryBytes)
                }
            }
        }
    }

    private data class Capture(val rgba: FloatArray, val width: Int, val passes: List<String>, val bytes: Long) {

        private val height get() = rgba.size / (4 * width)

        fun assertPixel(red: Int, green: Int, blue: Int) {
            val expected = listOf(red, green, blue)
            val center = (width * (height / 2) + width / 2) * 4
            val rgb = List(3) { (rgba[center + it] * 255f).roundToInt() }
            assertTrue(rgb.indices.all { abs(rgb[it] - expected[it]) <= 1 }, "Expected $expected, read $rgb")
        }

        fun bloomAt(index: Int): Float {
            val centerX = (index / 4) % width
            val centerY = (index / 4) / width
            var glow = 0.0
            var total = 0.0
            for (row in -3..3) {
                for (column in -3..3) {
                    val weight = exp(-(column * column + row * row) * 0.22)
                    val x = (centerX + 2 * column).coerceIn(0, width - 1)
                    val y = (centerY + 2 * row).coerceIn(0, height - 1)
                    val value = rgba[(y * width + x) * 4 + index % 4]
                    glow += weight * maxOf(0f, value - 1f)
                    total += weight
                }
            }
            return rgba[index] + (glow / total).toFloat()
        }
    }

    companion object {

        private const val SIZE = 8
        private const val SCENE = "scene"
        private const val ENVIRONMENT = "environment"
        private const val PRESENT = "present"
        private const val PATTERN = """
            vec3(gl_FragCoord.x < 1.0 ? 31.0 : (gl_FragCoord.y < 1.0 ? -0.5 : 0.99),
                 ivec2(gl_FragCoord.xy) == ivec2(9, 6) ? 16.0 : 1.0,
                 float((int(gl_FragCoord.x) * 7 + int(gl_FragCoord.y) * 11) % 23) * 0.25)
        """
    }
}
