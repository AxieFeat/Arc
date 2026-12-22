package arc.demo.screen

import arc.demo.shader.VertexFormatContainer
import arc.graphics.Drawer
import arc.graphics.DrawerMode
import arc.util.Color

internal fun Drawer.buildCrosshair() = begin(DrawerMode.LINES, VertexFormatContainer.positionColor).use { buffer ->
    val crossSize = 1f / 20f
    buffer.addVertex(0f - crossSize, 0f, 0f).setColor(Color.RED)
    buffer.addVertex(0f + crossSize, 0f, 0f).setColor(Color.RED)

    buffer.addVertex(0f, 0f - crossSize, 0f).setColor(Color.RED)
    buffer.addVertex(0f, 0f + crossSize, 0f).setColor(Color.RED)

    buffer.build()
}
