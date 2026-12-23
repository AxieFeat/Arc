package arc.demo.world

import arc.graphics.DrawBuffer
import arc.model.Face
import arc.util.Color

// The dispatcher consumes each face immediately, so all quads can share the same four corners.
internal class FaceGeometry {

    private val corners = Array(4) { FloatArray(4) }

    fun vertices(
        face: Face,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        ao: FloatArray,
        light: Float
    ): Array<FloatArray> {
        when (face) {
            Face.UP -> {
                set(0, x1, y2, z1, light * (1f - ao[2] - ao[3] - ao[4]))
                set(1, x1, y2, z2, light * (1f - ao[2] - ao[1] - ao[5]))
                set(2, x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6]))
                set(3, x2, y2, z1, light * (1f - ao[0] - ao[3] - ao[7]))
            }
            Face.DOWN -> {
                set(0, x1, y1, z2, light * (1f - ao[2] - ao[1] - ao[5]))
                set(1, x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4]))
                set(2, x2, y1, z1, light * (1f - ao[0] - ao[3] - ao[7]))
                set(3, x2, y1, z2, light * (1f - ao[0] - ao[1] - ao[6]))
            }
            Face.NORTH -> {
                set(0, x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4]))
                set(1, x1, y2, z1, light * (1f - ao[0] - ao[3] - ao[7]))
                set(2, x2, y2, z1, light * (1f - ao[0] - ao[1] - ao[6]))
                set(3, x2, y1, z1, light * (1f - ao[2] - ao[1] - ao[5]))
            }
            Face.SOUTH -> {
                set(0, x2, y1, z2, light * (1f - ao[2] - ao[1] - ao[5]))
                set(1, x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6]))
                set(2, x1, y2, z2, light * (1f - ao[0] - ao[3] - ao[7]))
                set(3, x1, y1, z2, light * (1f - ao[2] - ao[3] - ao[4]))
            }
            Face.WEST -> {
                set(0, x1, y1, z2, light * (1f - ao[1] - ao[2] - ao[5]))
                set(1, x1, y2, z2, light * (1f - ao[0] - ao[1] - ao[6]))
                set(2, x1, y2, z1, light * (1f - ao[0] - ao[3] - ao[7]))
                set(3, x1, y1, z1, light * (1f - ao[2] - ao[3] - ao[4]))
            }
            Face.EAST -> {
                set(0, x2, y1, z1, light * (1f - ao[2] - ao[3] - ao[4]))
                set(1, x2, y2, z1, light * (1f - ao[0] - ao[3] - ao[7]))
                set(2, x2, y2, z2, light * (1f - ao[0] - ao[1] - ao[6]))
                set(3, x2, y1, z2, light * (1f - ao[2] - ao[1] - ao[5]))
            }
        }

        return corners
    }

    fun addQuad(
        buffer: DrawBuffer,
        uMin: Float, vMin: Float, uMax: Float, vMax: Float,
        vertices: Array<FloatArray>,
        emission: Color? = null
    ) {

        buffer.addCorner(vertices[0], uMin, vMax, emission)
        buffer.addCorner(vertices[1], uMin, vMin, emission)
        buffer.addCorner(vertices[2], uMax, vMin, emission)
        buffer.addCorner(vertices[2], uMax, vMin, emission)
        buffer.addCorner(vertices[3], uMax, vMax, emission)
        buffer.addCorner(vertices[0], uMin, vMax, emission)
    }

    private fun toColorValue(v: Float) = (v.coerceIn(0f, 1f) * 255).toInt()

    private fun DrawBuffer.addCorner(vertex: FloatArray, u: Float, v: Float, emission: Color?) {
        val intensity = toColorValue(vertex[3])
        addVertex(vertex[0], vertex[1], vertex[2])
            .setTexture(u, v)
            .setColor(
                maxOf(intensity, emission?.red ?: 0),
                maxOf(intensity, emission?.green ?: 0),
                maxOf(intensity, emission?.blue ?: 0),
                255
            )
    }

    private fun set(index: Int, x: Float, y: Float, z: Float, light: Float) {
        val vertex = corners[index]
        vertex[0] = x
        vertex[1] = y
        vertex[2] = z
        vertex[3] = light
    }
}
