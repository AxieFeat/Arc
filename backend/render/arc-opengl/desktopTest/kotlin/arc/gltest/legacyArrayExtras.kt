package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals
import org.lwjgl.opengl.GL
import org.lwjgl.opengl.GL43C

internal typealias LegacyArray = arc.gl.graphics.vertex.GlVertexArrayBuffer
internal typealias LegacyBuffer = arc.gl.graphics.vertex.GlVertexBuffer

/** Separate-format VAOs source effective stride from the binding; the legacy pointer-stride query can be zero. */
internal fun checkVertexStride(location: Int, expected: Int) {
    val caps = GL.getCapabilities()
    val legacy = NativeGl.glGetVertexAttribi(location, NativeGl.GL_VERTEX_ATTRIB_ARRAY_STRIDE)
    if (caps.OpenGL43 || caps.GL_ARB_vertex_attrib_binding) {
        val binding = NativeGl.glGetVertexAttribi(location, GL43C.GL_VERTEX_ATTRIB_BINDING)
        assertEquals(expected, NativeGl.glGetIntegeri(GL43C.GL_VERTEX_BINDING_STRIDE, binding))
        if (legacy != 0) assertEquals(expected, legacy)
    } else {
        assertEquals(expected, legacy)
    }
}
