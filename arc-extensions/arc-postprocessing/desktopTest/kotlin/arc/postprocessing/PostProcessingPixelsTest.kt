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
import java.nio.ByteBuffer
import kotlin.math.abs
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
            assertEquals(listOf(SCENE, "environment", "gamma", PRESENT), encoded.passes)
            // HDR scene has three colors and depth, but each fullscreen output carries one color only.
            assertEquals(SIZE * SIZE * (28L + 8 + 4), encoded.bytes)

            val antialiased = capture(effects + Effect.FXAA, input)
            antialiased.assertPixel(0, 6, 255)
            assertEquals(listOf(SCENE, "environment", "aces", "gamma", PRESENT), antialiased.passes)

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

    private class Fixture(private val context: RenderContext, private val screen: Fullscreen, private val environment: Environment) {

        fun capture(
            effects: Set<Effect>,
            input: String,
            inspect: Set<String> = emptySet(),
        ): Capture {
            val scene = Attachment(SIZE, SIZE, format = PixelFormat.RGBA16F, colors = 3)
            val source = "#version 410\nout vec4 result;\nvoid main() { result = vec4($input, 1.0); }"
            return context.device.createRenderTarget(SIZE, SIZE).use { target ->
                RenderGraph(context) {
                    import("destination", target)
                    transient("color", scene)
                    pass(SCENE, emptySet(), "color", textureUnits = emptySet()) {
                        context.clearTarget(0f, 0f, 0f, 1f, depth = true)
                        screen.draw(source)
                    }
                }.use { graph ->
                    graph.install(PostProcessing(screen, scene, environment, effects))
                    graph.compose {
                        val encoded = color
                        pass(PRESENT, setOf(encoded) + inspect, "destination", textureUnits = setOf(0)) {
                            screen.draw(Fullscreen.COPY, get(encoded).colorTexture)
                        }
                    }
                    graph.execute(RenderFrame(Matrix4.IDENTITY, SIZE, SIZE))
                    val rgba = ByteBuffer.allocateDirect(4)
                    context.beginScopedPass(emptySet()).use {
                        context.bindTarget(target)
                        GL11.glReadPixels(SIZE / 2, SIZE / 2, 1, 1, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, rgba)
                    }
                    Capture(List(3) { rgba[it].toInt() and 255 }, graph.dump.lines().map { it.substringBefore(':') }, graph.temporaryBytes)
                }
            }
        }
    }

    private data class Capture(val rgb: List<Int>, val passes: List<String>, val bytes: Long) {

        fun assertPixel(red: Int, green: Int, blue: Int) {
            val expected = listOf(red, green, blue)
            assertTrue(rgb.indices.all { abs(rgb[it] - expected[it]) <= 1 }, "Expected $expected, read $rgb")
        }
    }

    companion object {

        private const val SIZE = 8
        private const val SCENE = "scene"
        private const val PRESENT = "present"
    }
}
