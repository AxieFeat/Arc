package arc.gltest

import org.junit.jupiter.api.Assertions.assertEquals

internal typealias LegacyArray = arc.gles.graphics.vertex.GlesVertexArrayBuffer
internal typealias LegacyBuffer = arc.gles.graphics.vertex.GlesVertexBuffer

internal fun checkVertexStride(location: Int, expected: Int) {
    val value = IntArray(4)
    NativeGl.glGetVertexAttribiv(location, NativeGl.GL_VERTEX_ATTRIB_ARRAY_STRIDE, value)
    assertEquals(expected, value[0])
}
