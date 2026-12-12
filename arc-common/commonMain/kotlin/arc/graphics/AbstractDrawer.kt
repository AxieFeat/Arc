package arc.graphics

import arc.graphics.vertex.VertexBuffer
import korlibs.math.geom.Matrix4

abstract class AbstractDrawer(private val context: RenderContext) : Drawer {

    private val identity = Matrix4()

    final override fun draw(buffer: VertexBuffer) {
        draw(identity, buffer)
    }

    final override fun draw(matrix: Matrix4, buffer: VertexBuffer) {
        if (buffer.vertices == 0) return

        context.shader.setUniform("modelMatrix", matrix)

        drawVertices(buffer)
    }

    protected abstract fun drawVertices(buffer: VertexBuffer)
}
