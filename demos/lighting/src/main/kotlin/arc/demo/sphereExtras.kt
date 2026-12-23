package arc.demo

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val RINGS = 24
private const val SLICES = 48
private const val RADIUS = 0.45f
private val order = intArrayOf(0, 1, 2, 0, 2, 3)

internal fun Demo.sphere(): Mesh {
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.NORMAL)
        .add(VertexFormatElement.PADDING)
        .build()
    val words = RINGS * SLICES * order.size * format.nextOffset / Float.SIZE_BYTES
    val buffer = context.drawer.begin(DrawerMode.TRIANGLES, format, words).use { vertices ->
        for (ring in 0 until RINGS) {
            for (slice in 0 until SLICES) {
                for (corner in order) {
                    val u = (slice + if (corner == 1 || corner == 2) 1 else 0).toFloat() / SLICES
                    val v = (ring + if (corner >= 2) 1 else 0).toFloat() / RINGS
                    val longitude = u * 2f * PI.toFloat()
                    val latitude = (v - 0.5f) * PI.toFloat()
                    val x = cos(latitude) * cos(longitude)
                    val y = sin(latitude)
                    val z = -cos(latitude) * sin(longitude)
                    vertices.addVertex(x * RADIUS, y * RADIUS, z * RADIUS).setTexture(u, 1f - v).setNormal(x, y, z)
                }
            }
        }

        vertices.buildArray()
    }

    return Mesh(own(buffer))
}
