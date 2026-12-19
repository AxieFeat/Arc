package arc.gles

import android.opengl.GLES30
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * An owned vertex stream. All calls require its EGL context to be current.
 */
class AndroidBuffer(data: FloatArray) : AutoCloseable {

    private val name = IntArray(1)

    init {
        val size = data.size * Float.SIZE_BYTES
        val source = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).asFloatBuffer()
        source.put(data).flip()
        GLES30.glGenBuffers(1, name, 0)
        check(name[0] != 0)
        bind()
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, size, source, GLES30.GL_STATIC_DRAW)
    }

    fun bind() {
        check(name[0] != 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, name[0])
    }

    override fun close() {
        if (name[0] == 0) return
        GLES30.glDeleteBuffers(1, name, 0)
        name[0] = 0
    }
}
