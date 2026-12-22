package arc.gl.graphics

import arc.graphics.GpuTimer
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL33C as GL
import org.lwjgl.opengl.GL44C

/** Uses timestamp counters rather than begin/end query targets, so independent timers can overlap. */
internal class GlGpuTimer(
    private val device: GlGraphicsDevice,
    capacity: Int,
    counterBits: Int
) : GlContextResource(), GpuTimer {

    private val slots = TimestampSlots(capacity, counterBits)
    private val ids = IntArray(capacity * 2)
    private val queryBuffers = getCapabilities().let { it.OpenGL44 || it.GL_ARB_query_buffer_object }
    private var closed = false

    init {
        GL.glGenQueries(ids)
        if (ids.any { it == 0 }) {
            GL.glDeleteQueries(ids)
            error("Could not allocate timestamp query names")
        }
    }

    override fun begin(): Boolean {
        checkOpen()
        return slots.begin(::stamp)
    }

    override fun end() {
        checkOpen()
        slots.end(::stamp)
    }

    override fun poll(): Long? {
        checkOpen()
        if (!slots.hasPending) return null
        // When a query buffer is bound, the address argument means a GPU buffer offset, not a CPU pointer.
        val previous = if (queryBuffers) GL.glGetInteger(GL44C.GL_QUERY_BUFFER_BINDING) else 0
        if (previous != 0) GL.glBindBuffer(GL44C.GL_QUERY_BUFFER, 0)
        return try {
            slots.poll(::available, ::value)
        } finally {
            if (previous != 0) GL.glBindBuffer(GL44C.GL_QUERY_BUFFER, previous)
        }
    }

    override fun cleanup() {
        if (closed) return
        val current = isCurrentContext()
        closed = true
        device.forgetTimer(this)
        if (current) GL.glDeleteQueries(ids)
    }

    private fun stamp(index: Int) {
        GL.glQueryCounter(ids[index], GL.GL_TIMESTAMP)
    }

    private fun available(index: Int): Boolean = GL.glGetQueryObjecti(ids[index], GL.GL_QUERY_RESULT_AVAILABLE) != GL.GL_FALSE

    private fun value(index: Int): Long = GL.glGetQueryObjectui64(ids[index], GL.GL_QUERY_RESULT)

    private fun checkOpen() {
        check(!closed) { "GPU timer is closed" }
        requireCurrentContext()
        device.checkCurrent()
    }
}
