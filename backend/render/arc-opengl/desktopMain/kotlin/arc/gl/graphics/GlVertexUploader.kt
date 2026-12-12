package arc.gl.graphics

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexType
import arc.graphics.vertex.forEachAttribute
import java.util.WeakHashMap
import org.lwjgl.opengl.ARBVertexArrayObject.glBindVertexArray
import org.lwjgl.opengl.ARBVertexArrayObject.glGenVertexArrays
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.GL_BYTE
import org.lwjgl.opengl.GL11.GL_FLOAT
import org.lwjgl.opengl.GL11.GL_INT
import org.lwjgl.opengl.GL11.GL_LINES
import org.lwjgl.opengl.GL11.GL_LINE_STRIP
import org.lwjgl.opengl.GL11.GL_SHORT
import org.lwjgl.opengl.GL11.GL_TRIANGLES
import org.lwjgl.opengl.GL11.GL_TRIANGLE_FAN
import org.lwjgl.opengl.GL11.GL_TRIANGLE_STRIP
import org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE
import org.lwjgl.opengl.GL11.GL_UNSIGNED_INT
import org.lwjgl.opengl.GL11.GL_UNSIGNED_SHORT
import org.lwjgl.opengl.GL11.glDrawArrays
import org.lwjgl.opengl.GL20.glDisableVertexAttribArray
import org.lwjgl.opengl.GL20.glEnableVertexAttribArray
import org.lwjgl.opengl.GL20.glVertexAttribPointer
import org.lwjgl.opengl.GL30.glVertexAttribIPointer
import org.lwjgl.opengl.GLCapabilities

internal object GlVertexUploader {

    private val arrays = WeakHashMap<GLCapabilities, Int>()
    private var vao = 0
    private var generation = 0L

    private fun currentVertexArray(): Int {
        val current = GlContextIdentity.current()
        check(current != 0L) { "An OpenGL context must be current" }
        if (current != generation) {
            generation = current
            vao = arrays.getOrPut(GL.getCapabilities()) { glGenVertexArrays() }
        }
        return vao
    }

    @JvmStatic
    @Throws(RuntimeException::class)
    fun draw(vertexBuffer: VertexBuffer) {
        if (vertexBuffer.vertices == 0) return

        if (vertexBuffer is VertexArrayBuffer) {
            vertexBuffer.bind()
            glDrawArrays(vertexBuffer.mode.nativeMode(), 0, vertexBuffer.vertices)
            return
        }

        glBindVertexArray(currentVertexArray())

        vertexBuffer.bind()

        bindAttributes(vertexBuffer.format)

        glDrawArrays(vertexBuffer.mode.nativeMode(), 0, vertexBuffer.vertices)

        vertexBuffer.format.forEachAttribute { index, _, _ ->
            glDisableVertexAttribArray(index)
        }

        glBindVertexArray(0)
    }

    fun bindAttributes(format: VertexFormat) {
        format.forEachAttribute { index, element, offset ->
            glEnableVertexAttribArray(index)

            val type = when (element.type) {
                VertexType.FLOAT -> GL_FLOAT
                VertexType.INT -> GL_INT
                VertexType.UINT -> GL_UNSIGNED_INT
                VertexType.SHORT -> GL_SHORT
                VertexType.USHORT -> GL_UNSIGNED_SHORT
                VertexType.BYTE -> GL_BYTE
                VertexType.UBYTE -> GL_UNSIGNED_BYTE
            }

            if (element.type == VertexType.INT || element.type == VertexType.UINT) {
                glVertexAttribIPointer(index, element.count, type, format.nextOffset, offset.toLong())
            } else {
                val normalized = element.type == VertexType.BYTE || element.type == VertexType.UBYTE
                glVertexAttribPointer(index, element.count, type, normalized, format.nextOffset, offset.toLong())
            }
        }
    }

    private fun DrawerMode.nativeMode(): Int = when (this) {
        DrawerMode.LINES -> GL_LINES
        DrawerMode.LINE_STRIP -> GL_LINE_STRIP
        DrawerMode.TRIANGLES -> GL_TRIANGLES
        DrawerMode.TRIANGLE_STRIP -> GL_TRIANGLE_STRIP
        DrawerMode.TRIANGLE_FAN -> GL_TRIANGLE_FAN
    }
}
