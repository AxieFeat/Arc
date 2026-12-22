package arc.gl.graphics

import arc.graphics.vertex.VertexType
import org.lwjgl.opengl.GL11C as GL

internal val VertexType.nativeScalar: Int
    get() = when (this) {
        VertexType.FLOAT -> GL.GL_FLOAT
        VertexType.INT -> GL.GL_INT
        VertexType.UINT -> GL.GL_UNSIGNED_INT
        VertexType.SHORT -> GL.GL_SHORT
        VertexType.USHORT -> GL.GL_UNSIGNED_SHORT
        VertexType.BYTE -> GL.GL_BYTE
        VertexType.UBYTE -> GL.GL_UNSIGNED_BYTE
    }

internal val VertexType.isIntegerInput get() = this == VertexType.INT || this == VertexType.UINT

internal val VertexType.isNormalizedInput get() = this == VertexType.BYTE || this == VertexType.UBYTE
