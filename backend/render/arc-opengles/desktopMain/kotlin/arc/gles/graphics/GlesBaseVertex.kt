package arc.gles.graphics

import arc.graphics.GeometryDraw
import org.lwjgl.opengles.EXTDrawElementsBaseVertex as Ext
import org.lwjgl.opengles.GLES.getCapabilities
import org.lwjgl.opengles.GLES32
import org.lwjgl.opengles.GLESCapabilities
import org.lwjgl.opengles.OESDrawElementsBaseVertex as Oes

/** Signed vertex bias is core in ES 3.2 and optional through two distinct entry-point families on older contexts. */
internal enum class GlesBaseVertex {

    NONE, CORE, EXT, OES;

    fun draw(command: GeometryDraw, mode: Int, type: Int, bias: Int) {
        val size = command.section.count
        val offset = command.indexOffset
        val count = command.count
        val instanced = command.instances != null
        when (this) {
            CORE -> {
                if (instanced) GLES32.glDrawElementsInstancedBaseVertex(mode, size, type, offset, count, bias)
                else GLES32.glDrawElementsBaseVertex(mode, size, type, offset, bias)
            }
            EXT -> {
                if (instanced) Ext.glDrawElementsInstancedBaseVertexEXT(mode, size, type, offset, count, bias)
                else Ext.glDrawElementsBaseVertexEXT(mode, size, type, offset, bias)
            }
            OES -> {
                if (instanced) Oes.glDrawElementsInstancedBaseVertexOES(mode, size, type, offset, count, bias)
                else Oes.glDrawElementsBaseVertexOES(mode, size, type, offset, bias)
            }
            NONE -> {
                throw UnsupportedOperationException("Signed base vertex is unavailable")
            }
        }
    }

    companion object {

        fun current(capabilities: GLESCapabilities = getCapabilities()): GlesBaseVertex = when {
            capabilities.GLES32 -> CORE
            capabilities.GL_EXT_draw_elements_base_vertex -> EXT
            capabilities.GL_OES_draw_elements_base_vertex -> OES
            else -> NONE
        }
    }
}
