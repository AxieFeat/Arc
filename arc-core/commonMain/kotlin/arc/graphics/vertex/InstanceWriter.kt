package arc.graphics.vertex

import arc.util.Color
import korlibs.math.geom.Matrix4

/**
 * Matrices occupy four consecutive columns. Custom records are supplied as one packed stride.
 */
interface InstanceWriter {

    /**
     * Append a transform with optional normalized color.
     *
     * @param matrix Transform to store in the instance record.
     * @param color Optional color stored alongside the transform.
     */
    fun add(matrix: Matrix4, color: Color? = null)

    /**
     * Append one custom record in the selected vertex format.
     *
     * @param record Packed bytes for one instance.
     */
    fun add(record: ByteArray)
}
