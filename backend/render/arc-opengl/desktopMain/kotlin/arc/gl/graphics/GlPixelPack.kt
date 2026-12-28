package arc.gl.graphics

import arc.graphics.LinearReadback
import arc.graphics.LinearReadback.Clamp
import org.lwjgl.opengl.GL11C.GL_FALSE
import org.lwjgl.opengl.GL11C.GL_NO_ERROR
import org.lwjgl.opengl.GL11C.GL_PACK_ALIGNMENT
import org.lwjgl.opengl.GL11C.GL_PACK_LSB_FIRST
import org.lwjgl.opengl.GL11C.GL_PACK_ROW_LENGTH
import org.lwjgl.opengl.GL11C.GL_PACK_SKIP_PIXELS
import org.lwjgl.opengl.GL11C.GL_PACK_SKIP_ROWS
import org.lwjgl.opengl.GL11C.GL_PACK_SWAP_BYTES
import org.lwjgl.opengl.GL11C.GL_READ_BUFFER
import org.lwjgl.opengl.GL11C.GL_TRUE
import org.lwjgl.opengl.GL11C.glGetError
import org.lwjgl.opengl.GL11C.glGetInteger
import org.lwjgl.opengl.GL11C.glPixelStorei
import org.lwjgl.opengl.GL11C.glReadBuffer
import org.lwjgl.opengl.GL11C.glReadPixels
import org.lwjgl.opengl.GL15C.glBindBuffer
import org.lwjgl.opengl.GL21C.GL_PIXEL_PACK_BUFFER
import org.lwjgl.opengl.GL21C.GL_PIXEL_PACK_BUFFER_BINDING
import org.lwjgl.opengl.GL30C.GL_CLAMP_READ_COLOR
import org.lwjgl.opengl.GL30C.GL_COLOR_ATTACHMENT0
import org.lwjgl.opengl.GL30C.GL_FIXED_ONLY
import org.lwjgl.opengl.GL30C.glClampColor
import java.nio.ByteBuffer

internal class GlPixelPack : AutoCloseable {

    private val selection = glGetInteger(GL_READ_BUFFER)
    private val buffer = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING)
    private val clamp = glGetInteger(GL_CLAMP_READ_COLOR)
    private val previous = IntArray(FIELDS.size) { glGetInteger(FIELDS[it]) }

    private var during: Clamp? = null
    private var after: Clamp? = null
    private var isTransferred = false
    private var isRestored = false

    init {
        check(glGetError() == GL_NO_ERROR) { "Cannot snapshot pixel transfer state" }
    }

    fun transfer(width: Int, height: Int, format: Int, type: Int, storage: ByteBuffer) {
        prepare()
        glReadPixels(0, 0, width, height, format, type, storage)

        check(glGetError() == GL_NO_ERROR) { TRANSFER_ERROR }
        isTransferred = true
    }

    fun evidence(pixels: FloatArray): LinearReadback {
        check(isTransferred && isRestored) { "Transfer measurements are incomplete" }

        return GlLinearReadback(pixels, policy(clamp), checkNotNull(during), checkNotNull(after), isRestored)
    }

    override fun close() {
        for (index in FIELDS.indices) {
            glPixelStorei(FIELDS[index], previous[index])
        }
        glClampColor(GL_CLAMP_READ_COLOR, clamp)
        glReadBuffer(selection)
        glBindBuffer(GL_PIXEL_PACK_BUFFER, buffer)

        after = policy(glGetInteger(GL_CLAMP_READ_COLOR))
        val restored = glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) == buffer &&
                glGetInteger(GL_READ_BUFFER) == selection &&
                FIELDS.indices.all { glGetInteger(FIELDS[it]) == previous[it] }

        check(glGetError() == GL_NO_ERROR && after == policy(clamp) && restored) { "Pixel transfer state was not restored" }
        isRestored = restored
    }

    private fun prepare() {
        // A bound transfer buffer changes a client pointer into a byte offset.
        glBindBuffer(GL_PIXEL_PACK_BUFFER, 0)
        glReadBuffer(GL_COLOR_ATTACHMENT0)
        glClampColor(GL_CLAMP_READ_COLOR, GL_FALSE)
        for (field in FIELDS) {
            glPixelStorei(field, packedValue(field))
        }

        check(glGetInteger(GL_PIXEL_PACK_BUFFER_BINDING) == 0 &&
                glGetInteger(GL_READ_BUFFER) == GL_COLOR_ATTACHMENT0 &&
                FIELDS.all { glGetInteger(it) == packedValue(it) }) { "Unsafe client readback layout" }

        during = policy(glGetInteger(GL_CLAMP_READ_COLOR))
        check(during == Clamp.DISABLED && glGetError() == GL_NO_ERROR) { "Cannot select unclamped readback" }
    }

    private fun packedValue(field: Int): Int = if (field == GL_PACK_ALIGNMENT) 1 else 0

    private fun policy(value: Int): Clamp = when (value) {
        GL_FALSE -> Clamp.DISABLED
        GL_TRUE -> Clamp.ENABLED
        GL_FIXED_ONLY -> Clamp.FIXED_POINT_ONLY
        else -> error("Unknown color transfer policy")
    }

    internal companion object {

        const val TRANSFER_ERROR = "Graphics error before or during readback"
        private val FIELDS = intArrayOf(
            GL_PACK_ALIGNMENT,
            GL_PACK_ROW_LENGTH,
            GL_PACK_SKIP_ROWS,
            GL_PACK_SKIP_PIXELS,
            GL_PACK_SWAP_BYTES,
            GL_PACK_LSB_FIRST,
        )
    }
}
