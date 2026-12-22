package arc.display

import arc.graphics.DrawBuffer
import arc.graphics.vertex.VertexArrayBuffer
import arc.input.mouse.PLANE_HEIGHT
import arc.input.mouse.PLANE_WIDTH
import arc.shader.FrameBuffer

// Six vertices, each containing three position and two texture coordinates.
internal const val DISPLAY_VERTEX_WORDS = 30

/** Owns the geometry and target together, including while the vertex upload is in progress. */
internal class DisplaySurface private constructor(val target: FrameBuffer, val geometry: VertexArrayBuffer) : AutoCloseable {

    private var closed = false

    fun requireOpen() {
        check(!closed) { "Display is closed" }
    }

    override fun close() {
        if (closed) return
        closed = true
        AutoCloseable { target.cleanup() }.use { geometry.cleanup() }
    }

    companion object {

        fun create(target: FrameBuffer, openWriter: () -> DrawBuffer): DisplaySurface {
            var uploaded: VertexArrayBuffer? = null
            try {
                openWriter().use { writer ->
                    writer.addVertex(0f, PLANE_HEIGHT, 0f).setTexture(0f, 1f)
                    writer.addVertex(0f, 0f, 0f).setTexture(0f, 0f)
                    writer.addVertex(PLANE_WIDTH, 0f, 0f).setTexture(1f, 0f)

                    writer.addVertex(0f, PLANE_HEIGHT, 0f).setTexture(0f, 1f)
                    writer.addVertex(PLANE_WIDTH, 0f, 0f).setTexture(1f, 0f)
                    writer.addVertex(PLANE_WIDTH, PLANE_HEIGHT, 0f).setTexture(1f, 1f)
                    // Publish ownership before use closes the writer: close can fail after a successful upload.
                    uploaded = writer.buildArray()
                }
                return DisplaySurface(target, checkNotNull(uploaded))
            } catch (failure: Throwable) {
                tryRelease(failure) { uploaded?.cleanup() }
                tryRelease(failure) { target.cleanup() }
                throw failure
            }
        }

        private inline fun tryRelease(failure: Throwable, release: () -> Unit) {
            try {
                release()
            } catch (cleanupFailure: Throwable) {
                failure.addSuppressed(cleanupFailure)
            }
        }
    }
}
