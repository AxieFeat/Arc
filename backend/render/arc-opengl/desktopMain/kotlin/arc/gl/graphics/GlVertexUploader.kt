package arc.gl.graphics

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexArrayBuffer
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.forEachAttribute
import java.util.WeakHashMap
import org.lwjgl.opengl.ARBVertexArrayObject.glBindVertexArray
import org.lwjgl.opengl.ARBVertexArrayObject.glGenVertexArrays
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL11.GL_LINES
import org.lwjgl.opengl.GL11.GL_LINE_STRIP
import org.lwjgl.opengl.GL11.GL_TRIANGLES
import org.lwjgl.opengl.GL11.GL_TRIANGLE_FAN
import org.lwjgl.opengl.GL11.GL_TRIANGLE_STRIP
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

            val type = element.type.nativeScalar
            if (element.type.isIntegerInput) {
                glVertexAttribIPointer(index, element.count, type, format.nextOffset, offset.toLong())
            } else {
                glVertexAttribPointer(index, element.count, type, element.type.isNormalizedInput, format.nextOffset, offset.toLong())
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
