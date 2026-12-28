package arc.gltest

import org.lwjgl.opengl.GL11C.GL_PACK_ALIGNMENT
import org.lwjgl.opengl.GL11C.GL_PACK_LSB_FIRST
import org.lwjgl.opengl.GL11C.GL_PACK_ROW_LENGTH
import org.lwjgl.opengl.GL11C.GL_PACK_SKIP_PIXELS
import org.lwjgl.opengl.GL11C.GL_PACK_SKIP_ROWS
import org.lwjgl.opengl.GL11C.GL_PACK_SWAP_BYTES
import org.lwjgl.opengl.GL11C.GL_TRUE
import org.lwjgl.opengl.GL11C.glGetInteger
import org.lwjgl.opengl.GL11C.glPixelStorei

internal class ReadbackPackFixture : AutoCloseable {

    private val previous = LAYOUT.map { (field, _) -> glGetInteger(field) }

    fun install() {
        for ((field, value) in LAYOUT) {
            glPixelStorei(field, value)
        }
        requireInstalled()
    }

    fun requireInstalled() {
        check(LAYOUT.all { (field, value) -> glGetInteger(field) == value }) { "The caller's pixel layout was changed" }
    }

    override fun close() {
        LAYOUT.forEachIndexed { index, (field, _) -> glPixelStorei(field, previous[index]) }
    }

    private companion object {

        private const val ALIGNMENT = 8
        private const val ROW_LENGTH = 7
        private const val SKIPPED_PIXELS = 3
        private const val SKIPPED_ROWS = 1

        val LAYOUT = listOf(
            GL_PACK_ALIGNMENT to ALIGNMENT,
            GL_PACK_ROW_LENGTH to ROW_LENGTH,
            GL_PACK_SKIP_ROWS to SKIPPED_ROWS,
            GL_PACK_SKIP_PIXELS to SKIPPED_PIXELS,
            GL_PACK_SWAP_BYTES to GL_TRUE,
            GL_PACK_LSB_FIRST to GL_TRUE,
        )
    }
}
