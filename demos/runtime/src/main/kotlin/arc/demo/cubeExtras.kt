package arc.demo

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement

private val corners = intArrayOf(0, 1, 2, 0, 2, 3)

fun Demo.cube(): Mesh {
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.NORMAL)
        .add(VertexFormatElement.PADDING)
        .build()
    val point = FloatArray(3)
    val normal = FloatArray(3)
    val buffer = context.drawer.begin(DrawerMode.TRIANGLES, format).use { vertices ->
        repeat(6) { face ->
            val axis = face / 2
            val sign = if (face % 2 == 0) 1f else -1f
            normal.fill(0f)
            normal[axis] = sign

            for (corner in corners) {
                val u = if (corner == 1 || corner == 2) 1f else 0f
                val v = if (corner >= 2) 1f else 0f
                point[axis] = sign * 0.45f
                point[(axis + 1) % 3] = sign * (u - 0.5f) * 0.9f
                point[(axis + 2) % 3] = (v - 0.5f) * 0.9f

                vertices.addVertex(point[0], point[1], point[2])
                    .setTexture(u, 1f - v)
                    .setNormal(normal[0], normal[1], normal[2])
            }
        }

        vertices.buildArray()
    }

    return Mesh(own(buffer))
}
