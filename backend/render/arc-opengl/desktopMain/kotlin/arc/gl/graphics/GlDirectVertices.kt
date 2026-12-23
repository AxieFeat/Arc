package arc.gl.graphics

import arc.gl.graphics.vertex.GlVertexBuffer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexUsage
import arc.graphics.vertex.defineVertexStore
import arc.graphics.vertex.forEachAttribute
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL15C.glGenBuffers
import org.lwjgl.opengl.GL30C.glGenVertexArrays
import org.lwjgl.opengl.GL45C as Direct
import java.nio.ByteBuffer

/** Core 4.5 and ARB_direct_state_access expose the same unsuffixed buffer and VAO commands. */
internal object GlDirectVertices {

    private const val PORTABLE_BINDING_STRIDE = 2_048

    val supported: Boolean get() = GL.getCapabilities().let { it.OpenGL45 || it.GL_ARB_direct_state_access }

    fun createBuffer(): Int = if (supported) Direct.glCreateBuffers() else glGenBuffers()

    fun createArray(): Int = if (supported) Direct.glCreateVertexArrays() else glGenVertexArrays()

    fun write(id: Int, active: ByteBuffer, capacity: Int) {
        active.defineVertexStore(
            capacity,
            initialize = { Direct.glNamedBufferData(id, it, Direct.GL_STREAM_DRAW) },
            reserve = { Direct.glNamedBufferData(id, it, Direct.GL_STREAM_DRAW) },
            update = { Direct.glNamedBufferSubData(id, 0, it) },
        )
    }

    fun requireStride(format: VertexFormat) {
        if (format.nextOffset <= PORTABLE_BINDING_STRIDE || !GL.getCapabilities().OpenGL44) return
        if (format.elements.none { it.usage != VertexUsage.PADDING }) return
        val maximum = Direct.glGetInteger(Direct.GL_MAX_VERTEX_ATTRIB_STRIDE)
        require(format.nextOffset <= maximum) { "Vertex stride ${format.nextOffset} exceeds the device limit of $maximum bytes" }
    }

    fun configure(array: Int, data: GlVertexBuffer): Boolean {
        val format = data.format
        // Every attribute fits its stride, so each relative offset is within the guaranteed 0..2047 range.
        if (format.nextOffset > PORTABLE_BINDING_STRIDE) return false
        val caps = GL.getCapabilities()
        val separateBindings = caps.OpenGL43 || caps.GL_ARB_vertex_attrib_binding
        if (!caps.OpenGL45 && !(caps.GL_ARB_direct_state_access && separateBindings)) return false
        Direct.glVertexArrayVertexBuffer(array, 0, data.id, 0, format.nextOffset)
        format.forEachAttribute { index, element, offset ->
            Direct.glEnableVertexArrayAttrib(array, index)
            if (index != 0) Direct.glVertexArrayAttribBinding(array, index, 0)
            if (element.type.isIntegerInput) {
                Direct.glVertexArrayAttribIFormat(array, index, element.count, element.type.nativeScalar, offset)
            } else {
                Direct.glVertexArrayAttribFormat(array, index, element.count, element.type.nativeScalar, element.type.isNormalizedInput, offset)
            }
        }
        return true
    }
}
