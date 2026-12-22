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

    @Test
    fun replacementDrawsItsOwnImageAfterOldRendererCloses() {
        val host = browserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        try {
            val replacement = webGL(host.canvas, program(host.green))
            try {
                assertFails { replacement.triangles(0, 3, 1, white) }
                replacement.begin()
                previous.close()
                replacement.triangles(0, 3, 1, white)
                replacement.end()
                assertTrue(host.pixel(0, 255, 0))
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
    fun setupRestoresHostUnpackAndVertexBindings() {
        val host = browserCanvas()
        try {
            host.prepareUpload()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.uploadStateIntact())
                frame(renderer)
                assertTrue(host.pixel(255, 0, 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    @Test
    fun setupDoesNotConsumeAnUnrelatedHostError() {
        val host = browserCanvas()
        try {
            host.queueHostError()
            val renderer = webGL(host.canvas, program(host.red))
            try {
                assertTrue(host.receivedHostError())
                frame(renderer)
                assertTrue(host.pixel(255, 0, 0))
                assertEquals(0, host.error())
            } finally {
                renderer.close()
            }
        } finally {
            host.close()
        }
    }

    @Test
    fun sharedFramesRestoreHostBindingsRasterStateAndCanvasDrawSelection() {
        val host = browserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        val shared = webGL(host.canvas, program(host.green), WebGlStateMode.SHARED)
        try {
            frame(previous)
            host.prepareHostFrame()
            shared.begin()
            assertFails { previous.begin() }
            shared.triangles(0, 3, 1, white)
            shared.end()
            assertTrue(host.frameStateIntact())
            assertTrue(host.pixel(0, 255, 0))

            shared.begin()
            shared.close()
            assertTrue(host.frameStateIntact())
            frame(previous)
            assertTrue(host.pixel(255, 0, 0))
            assertEquals(0, host.error())
        } finally {
            shared.close()
            previous.close()
            host.close()
        }
    }

    @Test
    fun retiringTheSavedRendererDuringASharedFrameDoesNotRebindDeletedHandles() {
        val host = browserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        val shared = webGL(host.canvas, program(host.green), WebGlStateMode.SHARED)
        try {
            frame(previous)
            shared.begin()
            previous.close()
            shared.triangles(0, 3, 1, white)
            shared.end()
            assertTrue(host.pixel(0, 255, 0))
            assertTrue(host.drawObjectsUnbound())
            assertEquals(0, host.error())
        } finally {
            shared.close()
            previous.close()
            host.close()
        }
    }

    @Test
    fun dedicatedFramesDoNotQueryStateAndEmptyDrawsDoNotCallTheDriver() {
        val host = browserCanvas()
        val renderer = webGL(host.countedCanvas, program(host.green))
        try {
            val queries = host.queries
            renderer.begin()
            renderer.triangles(0, 0, 1, white)
            renderer.triangles(0, 3, 0, white)
            assertEquals(0, host.draws)
            assertEquals(0, host.uniforms)
            renderer.triangles(0, 3, 1, white)
            renderer.end()
            assertEquals(queries, host.queries)
            assertEquals(1, host.draws)
            assertEquals(1, host.uniforms)
            assertTrue(host.pixel(0, 255, 0))
        } finally {
            renderer.close()
            host.close()
        }
    }

    @Test
    fun contextLossDropsTransientFramesButRestorationRequiresNewResources() = runTest {
        val host = browserCanvas()
        val previous = webGL(host.canvas, program(host.red))
        try {
            val restored = host.loseAndRestore()
            // The browser has lost its objects but the host may not have received its event yet.
            frame(previous)
            restored.await()
            assertFails { previous.begin() }
            val replacement = webGL(host.canvas, program(host.green))
            try {
                previous.close()
                frame(replacement)
                assertTrue(host.pixel(0, 255, 0))
                assertEquals(0, host.error())
            } finally {
                replacement.close()
            }
        } finally {
            previous.close()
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

    private val white = floatArrayOf(1f, 1f, 1f, 1f)
}
