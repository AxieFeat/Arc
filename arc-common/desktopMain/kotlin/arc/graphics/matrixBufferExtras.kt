package arc.graphics

import korlibs.math.geom.Matrix3
import korlibs.math.geom.Matrix4
import java.nio.FloatBuffer
import org.lwjgl.system.MemoryStack

private const val MATRIX_3_ELEMENTS = 9

/**
 * Writes a column-major matrix into temporary storage on the current stack.
 *
 * @param value Matrix to upload.
 *
 * @return Buffer positioned at the first matrix element.
 */
fun MemoryStack.matrixBuffer(value: Matrix3): FloatBuffer {
    return mallocFloat(MATRIX_3_ELEMENTS)
        .put(value.v00)
        .put(value.v10)
        .put(value.v20)
        .put(value.v01)
        .put(value.v11)
        .put(value.v21)
        .put(value.v02)
        .put(value.v12)
        .put(value.v22)
        .flip()
}

private const val MATRIX_4_ELEMENTS = 16

/**
 * Writes a column-major matrix into temporary storage on the current stack.
 *
 * @param value Matrix to upload.
 *
 * @return Buffer positioned at the first matrix element.
 */
fun MemoryStack.matrixBuffer(value: Matrix4): FloatBuffer {
    return mallocFloat(MATRIX_4_ELEMENTS)
        .put(value.v00)
        .put(value.v10)
        .put(value.v20)
        .put(value.v30)
        .put(value.v01)
        .put(value.v11)
        .put(value.v21)
        .put(value.v31)
        .put(value.v02)
        .put(value.v12)
        .put(value.v22)
        .put(value.v32)
        .put(value.v03)
        .put(value.v13)
        .put(value.v23)
        .put(value.v33)
        .flip()
}
