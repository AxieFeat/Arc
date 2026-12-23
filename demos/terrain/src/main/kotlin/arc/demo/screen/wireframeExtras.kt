package arc.demo.screen

import arc.demo.shader.VertexFormatContainer
import arc.graphics.DrawerMode
import arc.util.Color
import korlibs.math.geom.Vector3F

import arc.graphics.Drawer
import arc.graphics.vertex.VertexBuffer

internal fun Drawer.buildWireframe(): VertexBuffer {
    return begin(DrawerMode.LINES, VertexFormatContainer.positionColor).use { buffer ->
        val (x0, y0, z0) = Vector3F(0f, 0f, 0f)
        val (x1, y1, z1) = Vector3F(1f, 1f, 1f)
        val color = Color.BLUE

        buffer.addVertex(x0, y0, z0).setColor(color)
        buffer.addVertex(x1, y0, z0).setColor(color)

        buffer.addVertex(x1, y0, z0).setColor(color)
        buffer.addVertex(x1, y0, z1).setColor(color)

        buffer.addVertex(x1, y0, z1).setColor(color)
        buffer.addVertex(x0, y0, z1).setColor(color)

        buffer.addVertex(x0, y0, z1).setColor(color)
        buffer.addVertex(x0, y0, z0).setColor(color)

        buffer.addVertex(x0, y1, z0).setColor(color)
        buffer.addVertex(x1, y1, z0).setColor(color)

        buffer.addVertex(x1, y1, z0).setColor(color)
        buffer.addVertex(x1, y1, z1).setColor(color)

        buffer.addVertex(x1, y1, z1).setColor(color)
        buffer.addVertex(x0, y1, z1).setColor(color)

        buffer.addVertex(x0, y1, z1).setColor(color)
        buffer.addVertex(x0, y1, z0).setColor(color)

        buffer.addVertex(x0, y0, z0).setColor(color)
        buffer.addVertex(x0, y1, z0).setColor(color)

        buffer.addVertex(x1, y0, z0).setColor(color)
        buffer.addVertex(x1, y1, z0).setColor(color)

        buffer.addVertex(x1, y0, z1).setColor(color)
        buffer.addVertex(x1, y1, z1).setColor(color)

        buffer.addVertex(x0, y0, z1).setColor(color)
        buffer.addVertex(x0, y1, z1).setColor(color)

        buffer.build()
    }
}
