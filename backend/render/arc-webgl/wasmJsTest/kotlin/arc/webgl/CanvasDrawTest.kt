@file:OptIn(ExperimentalWasmJsInterop::class)
package arc.webgl

import arc.graphics.CanvasProgram
import arc.graphics.CanvasRenderer
import kotlinx.coroutines.await
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

/** Runs against a real WebGL2 canvas in the module's browser test target. */
internal class CanvasDrawTest {

    private val white = floatArrayOf(1f, 1f, 1f, 1f)

    @Test
    fun drawsAfterReplacement() {
        val host = BrowserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        try {
            val replacement = webGL(host.canvas, program(host.green))
            try {
                assertFails { replacement.triangles(0, 3, 1, white) }
                replacement.begin()
                previous.close()
                replacement.triangles(0, 3, 1, white)
                replacement.end()
                assertTrue(host.pixel(red = 0, green = 255, blue = 0))
                assertEquals(0, host.error())
            } finally {
                replacement.close()
            }
        } finally {
            previous.close()
            host.close()
        }
    }

    @Test
    fun restoresUploadBindings() {
        val host = BrowserCanvas()
        try {
            host.unpack.prepare()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.unpack.intact)
                frame(renderer)
                assertTrue(host.pixel(red = 255, green = 0, blue = 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    @Test
    fun keepsPendingHostError() {
        val host = BrowserCanvas()
        try {
            host.queueHostError()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.receivedHostError())
                frame(renderer)
                assertTrue(host.pixel(red = 255, green = 0, blue = 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    @Test
    fun restoresSharedFrame() {
        val host = BrowserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        val shared = webGL(host.canvas, program(host.green), WebGlStateMode.SHARED)
        try {
            frame(previous)
            host.frame.prepare()
            shared.begin()
            assertFails { previous.begin() }
            shared.triangles(0, 3, 1, white)
            shared.end()
            assertTrue(host.frame.intact)
            assertTrue(host.pixel(red = 0, green = 255, blue = 0))

            shared.begin()
            shared.close()
            assertTrue(host.frame.intact)
            frame(previous)
            assertTrue(host.pixel(red = 255, green = 0, blue = 0))
            assertEquals(0, host.error())
        } finally {
            shared.close()
            previous.close()
            host.close()
        }
    }

    @Test
    fun dropsRetiredFrameBindings() {
        val host = BrowserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        val shared = webGL(host.canvas, program(host.green), WebGlStateMode.SHARED)
        try {
            frame(previous)
            shared.begin()
            previous.close()
            shared.triangles(0, 3, 1, white)
            shared.end()
            assertTrue(host.pixel(red = 0, green = 255, blue = 0))
            assertTrue(host.frame.unbound)
            assertEquals(0, host.error())
        } finally {
            shared.close()
            previous.close()
            host.close()
        }
    }

    @Test
    fun skipsQueriesAndEmptyDraws() {
        val host = BrowserCanvas()
        val renderer = webGL(host.calls.canvas, program(host.green))
        val scene = floatArrayOf(1f, 1f, 0f, 1f)
        val repeats = 8
        val negativeZero = -0f
        try {
            val queries = host.calls.queries
            renderer.begin()
            renderer.triangles(0, 0, 1, scene)
            renderer.triangles(0, 3, 0, scene)
            assertEquals(0, host.calls.draws)
            assertEquals(0, host.calls.uniforms)
            repeat(repeats) { renderer.triangles(0, 3, 1, scene) }
            assertEquals(repeats, host.calls.draws)
            assertEquals(1, host.calls.uniforms, "Consecutive draws with the same four values need one native uniform update")
            scene[2] = negativeZero
            renderer.triangles(0, 3, 1, scene)
            assertEquals(2, host.calls.uniforms, "The shader can distinguish signed zero")
            renderer.end()
            assertTrue(host.pixel(red = 0, green = 255, blue = 0))

            renderer.begin()
            renderer.triangles(0, 3, 1, scene)
            assertEquals(3, host.calls.uniforms, "Host code can change uniforms between Arc frames")
            scene[1] = 0f
            renderer.triangles(0, 3, 1, scene)
            renderer.end()
            assertEquals(queries, host.calls.queries)
            assertEquals(repeats + 3, host.calls.draws)
            assertEquals(4, host.calls.uniforms)
            assertTrue(host.pixel(red = 0, green = 0, blue = 0))
        } finally {
            renderer.close()
            host.close()
        }
    }

    @Test
    fun recoversAfterLoss() = runTest {
        val host = BrowserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        try {
            val restored = host.loss.restore()
            // The browser has lost its objects but the host may not have received its event yet.
            frame(previous)
            restored.await()
            assertFails { previous.begin() }
            val replacement = webGL(host.canvas, program(host.green))
            try {
                previous.close()
                frame(replacement)
                assertTrue(host.pixel(red = 0, green = 255, blue = 0))
                assertEquals(0, host.error())
            } finally {
                replacement.close()
            }
        } finally {
            previous.close()
            host.close()
        }
    }

    @Test
    fun uploadsBrowserSizedMedia() = runTest {
        val host = BrowserCanvas()
        try {
            val image = webGL(host.canvas, program(densityImage().await()))
            try {
                frame(image)
                assertTrue(host.pixel(red = 0, green = 255, blue = 0), "HTML image backing pixels must not be truncated to CSS dimensions")
                assertEquals(0, host.error())
            } finally {
                image.close()
            }
            val source = videoFrame()
            try {
                val video = webGL(host.canvas, program(source))
                try {
                    frame(video)
                    assertTrue(host.pixel(red = 255, green = 0, blue = 0), "Video frames do not expose canvas width/height properties")
                    assertEquals(0, host.error())
                } finally {
                    video.close()
                }
            } finally {
                source.close()
            }
        } finally {
            host.close()
        }
    }

    private fun program(image: JsAny) = CanvasProgram(
        floatArrayOf(-1f, -1f, 0f, 1f, 3f, -1f, 0f, 1f, -1f, 3f, 0f, 1f),
        intArrayOf(-1),
        image,
        "#version 300 es\nlayout(location=0) in vec4 point; void main(){gl_Position=point;}",
        "#version 300 es\nprecision highp float; uniform sampler2D image; uniform vec4 scene;" +
                "out vec4 color; void main(){color=texture(image,vec2(0.5))*scene;}",
    )

    private fun frame(renderer: CanvasRenderer) {
        renderer.begin()
        renderer.triangles(0, 3, 1, white)
        renderer.end()
    }
}
