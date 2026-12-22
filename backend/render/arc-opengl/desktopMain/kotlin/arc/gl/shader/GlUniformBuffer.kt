package arc.gl.shader

import arc.gl.graphics.GlContextResource
import arc.shader.UniformBuffer
import arc.buffer.nioView
import com.ditchoom.buffer.DirectJvmBuffer
import com.ditchoom.buffer.PlatformBuffer
import org.lwjgl.opengl.GL11.glGetInteger
import org.lwjgl.opengl.GL15.GL_DYNAMIC_DRAW
import org.lwjgl.opengl.GL15.glBindBuffer
import org.lwjgl.opengl.GL15.glBufferData
import org.lwjgl.opengl.GL15.glBufferSubData
import org.lwjgl.opengl.GL15.glDeleteBuffers
import org.lwjgl.opengl.GL15.glGenBuffers
import org.lwjgl.opengl.GL31.GL_UNIFORM_BUFFER
import org.lwjgl.opengl.GL31.GL_UNIFORM_BUFFER_BINDING
import org.lwjgl.system.MemoryUtil

internal class GlUniformBuffer(override val size: Int) : GlContextResource(), UniformBuffer {

    var id = 0
        private set
    private val cachedBuffer = MemoryUtil.memAlloc(size.also { require(it >= 0) { "Uniform buffer size must be nonnegative" } })
    private var closed = false

    init {
        id = glGenBuffers()
        val previous = glGetInteger(GL_UNIFORM_BUFFER_BINDING)
        try {
            bind()
            glBufferData(GL_UNIFORM_BUFFER, size.toLong(), GL_DYNAMIC_DRAW)
        } catch (failure: Throwable) {
            cleanup()
            throw failure
        } finally {
            glBindBuffer(GL_UNIFORM_BUFFER, previous)
        }
    }

    override fun update(data: PlatformBuffer) {
        requireCurrentContext()
        check(!closed) { CLOSED }
        require(data.remaining() <= size) { "Uniform update exceeds capacity $size" }
        cachedBuffer.clear()
        cachedBuffer.put(data.nioView())
        cachedBuffer.flip()
        val previous = glGetInteger(GL_UNIFORM_BUFFER_BINDING)
        try {
            bind()
            glBufferSubData(GL_UNIFORM_BUFFER, 0, cachedBuffer)
        } finally {
            glBindBuffer(GL_UNIFORM_BUFFER, previous)
        }
    }

    override fun update(size: Int, data: PlatformBuffer.() -> Unit) = update(0, size, data)

    override fun update(offset: Int, size: Int, data: PlatformBuffer.() -> Unit) {
        requireCurrentContext()
        check(!closed) { CLOSED }
        require(size in 0..this.size && offset in 0..this.size - size) { "Uniform update exceeds capacity" }
        val view = cachedBuffer.clear().slice(0, size).order(java.nio.ByteOrder.nativeOrder())
        DirectJvmBuffer(view).apply(data)
        val previous = glGetInteger(GL_UNIFORM_BUFFER_BINDING)
        try {
            bind()
            glBufferSubData(GL_UNIFORM_BUFFER, offset.toLong(), view.flip())
        } finally {
            glBindBuffer(GL_UNIFORM_BUFFER, previous)
        }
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
        if (isCurrentContext()) glDeleteBuffers(id)
        MemoryUtil.memFree(cachedBuffer)
        id = 0
        closed = true
    }

    object Factory : UniformBuffer.Factory {

        override fun create(size: Int): UniformBuffer = GlUniformBuffer(size)
    }
}

private const val CLOSED = "Uniform buffer is closed"
