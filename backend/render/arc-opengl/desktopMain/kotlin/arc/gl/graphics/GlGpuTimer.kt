package arc.gl.graphics

import arc.graphics.GpuTimer
import org.lwjgl.opengl.GL.getCapabilities
import org.lwjgl.opengl.GL33C as GL
import org.lwjgl.opengl.GL44C
import org.lwjgl.system.MemoryStack
import org.lwjgl.system.MemoryUtil.memGetInt
import org.lwjgl.system.MemoryUtil.memGetLong
import org.lwjgl.system.MemoryUtil.memPutInt
import org.lwjgl.system.MemoryUtil.memPutLong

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
        return MemoryStack.stackPush().use { stack ->
            // The four native getters are sequential. One aligned scalar avoids per-call NIO views.
            val scratch = stack.nmalloc(Long.SIZE_BYTES, Long.SIZE_BYTES)
            val previous = queryBuffer(scratch)
            // While a query buffer is bound, the result address means a GPU offset rather than a CPU pointer.
            if (previous != 0) GL.glBindBuffer(GL44C.GL_QUERY_BUFFER, 0)
            try {
                slots.poll({ available(it, scratch) }, { value(it, scratch) })
            } finally {
                if (previous != 0) GL.glBindBuffer(GL44C.GL_QUERY_BUFFER, previous)
            }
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

    private fun queryBuffer(scratch: Long): Int {
        if (!queryBuffers) return 0
        // Preserve the scalar getter's zero default if a native query fails without writing its result.
        memPutInt(scratch, 0)
        GL.nglGetIntegerv(GL44C.GL_QUERY_BUFFER_BINDING, scratch)
        return memGetInt(scratch)
    }

    private fun available(index: Int, scratch: Long): Boolean {
        memPutInt(scratch, GL.GL_FALSE)
        GL.nglGetQueryObjectiv(ids[index], GL.GL_QUERY_RESULT_AVAILABLE, scratch)
        return memGetInt(scratch) != GL.GL_FALSE
    }

    private fun value(index: Int, scratch: Long): Long {
        memPutLong(scratch, 0L)
        GL.nglGetQueryObjectui64v(ids[index], GL.GL_QUERY_RESULT, scratch)
        return memGetLong(scratch)
    }

    private fun checkOpen() {
        check(!closed) { "GPU timer is closed" }
        requireCurrentContext()
        device.checkCurrent()
    }
}
