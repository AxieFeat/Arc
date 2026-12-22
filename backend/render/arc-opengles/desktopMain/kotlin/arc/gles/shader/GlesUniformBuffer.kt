package arc.gles.shader

import arc.buffer.nioView
import arc.gles.graphics.GlesContextResource
import arc.shader.UniformBuffer
import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengles.GLES20.glGetInteger
import org.lwjgl.opengles.GLES30.GL_DYNAMIC_DRAW
import org.lwjgl.opengles.GLES30.GL_UNIFORM_BUFFER
import org.lwjgl.opengles.GLES30.GL_UNIFORM_BUFFER_BINDING
import org.lwjgl.opengles.GLES30.glBindBuffer
import org.lwjgl.opengles.GLES30.glBufferData
import org.lwjgl.opengles.GLES30.glBufferSubData
import org.lwjgl.opengles.GLES30.glDeleteBuffers
import org.lwjgl.opengles.GLES30.glGenBuffers
import org.lwjgl.system.MemoryUtil
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class GlesUniformBuffer(override val size: Int) : GlesContextResource(), UniformBuffer {

    var id = 0
        private set
    private var staging: ByteBuffer? = null
    private var writing = false
    private var closed = false

    init {
        require(size >= 0) { "Uniform buffer size must be nonnegative" }
        val previous = glGetInteger(GL_UNIFORM_BUFFER_BINDING)
        id = glGenBuffers()
        check(id != 0) { "Could not create uniform buffer" }
        try {
            glBindBuffer(GL_UNIFORM_BUFFER, id)
            glBufferData(GL_UNIFORM_BUFFER, size.toLong(), GL_DYNAMIC_DRAW)
        } catch (failure: Throwable) {
            cleanup()
            throw failure
        } finally {
            glBindBuffer(GL_UNIFORM_BUFFER, previous)
        }
    }

    override fun update(data: PlatformBuffer) {
        checkWritable()
        require(data.remaining() <= size) { "Uniform update exceeds capacity $size" }
        val source = data.nioView()
        if (!source.hasRemaining()) return
        val bytes = if (source.isDirect) source else staging(source.remaining()).put(source).flip()
        upload(0, bytes)
    }

    override fun update(size: Int, data: PlatformBuffer.() -> Unit) = update(0, size, data)

    override fun update(offset: Int, size: Int, data: PlatformBuffer.() -> Unit) {
        checkWritable()
        require(size in 0..this.size && offset in 0..this.size - size) { "Uniform update exceeds capacity" }
        val view = staging(size).slice(0, size).order(ByteOrder.nativeOrder())
        writing = true
        try {
            DirectJvmBuffer(view).apply(data)
        } finally {
            writing = false
        }
        view.flip()
        if (view.hasRemaining()) upload(offset, view)
    }

    private fun upload(offset: Int, bytes: ByteBuffer) {
        val previous = glGetInteger(GL_UNIFORM_BUFFER_BINDING)
        try {
            glBindBuffer(GL_UNIFORM_BUFFER, id)
            glBufferSubData(GL_UNIFORM_BUFFER, offset.toLong(), bytes)
        } finally {
            glBindBuffer(GL_UNIFORM_BUFFER, previous)
        }
    }

    private fun staging(required: Int): ByteBuffer {
        val previous = staging
        if (previous != null && previous.capacity() >= required) return previous.clear().limit(required)
        val next = MemoryUtil.memAlloc(required)
        staging = next
        MemoryUtil.memFree(previous)
        return next
    }

    private fun checkWritable() {
        checkedId()
        check(!writing) { "Cannot update a uniform buffer from inside its writer" }
    }

    fun checkedId(): Int {
        requireCurrentContext()
        check(!closed && id != 0) { CLOSED }
        return id
    }

    override fun bind() {
        requireCurrentContext()
        check(!closed) { CLOSED }
        glBindBuffer(GL_UNIFORM_BUFFER, id)
    }

    override fun unbind() {
        requireCurrentContext()
        glBindBuffer(GL_UNIFORM_BUFFER, 0)
    }

    override fun cleanup() {
        if (closed) return
        check(!writing) { "Cannot close a uniform buffer from inside its writer" }
        if (isCurrentContext()) glDeleteBuffers(id)
        MemoryUtil.memFree(staging)
        staging = null
        id = 0
        closed = true
    }

    object Factory : UniformBuffer.Factory {

        override fun create(size: Int): UniformBuffer = GlesUniformBuffer(size)
    }
}

private const val CLOSED = "Uniform buffer is closed"
