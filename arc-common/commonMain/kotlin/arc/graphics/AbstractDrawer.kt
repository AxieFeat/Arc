package arc.graphics

import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexBufferView
import korlibs.math.geom.Matrix4

abstract class AbstractDrawer(private val context: RenderContext) : Drawer {

    private val identity = Matrix4()

    final override fun draw(buffer: VertexBuffer) {
        draw(identity, buffer)
    }

    final override fun draw(matrix: Matrix4, buffer: VertexBuffer) {
        if (buffer.vertices == 0) return

        if (buffer is VertexBufferView) {
            val command = GeometryDraw(Mesh(buffer), MeshSection(0, buffer.vertices), null, 1, 0)
            command.validate(context.device)
            context.shader.setUniform("modelMatrix", matrix)
            drawGeometry(command)
        } else {
            context.shader.setUniform("modelMatrix", matrix)
            drawVertices(buffer)
        }
    }

    final override fun draw(mesh: Mesh, section: MeshSection, instances: InstanceBuffer?, count: Int, firstInstance: Int) {
        require(count >= 0 && firstInstance >= 0 && section.first <= mesh.count - section.count) { "Invalid draw interval" }
        if (section.count == 0 || count == 0) {
            instances?.checkRange(firstInstance, count)
            return
        }

        val command = GeometryDraw(mesh, section, instances, count, firstInstance)
        command.validate(context.device)
        drawGeometry(command)
    }

    protected open fun drawGeometry(draw: GeometryDraw): Unit = throw UnsupportedOperationException("Mesh drawing is unavailable")

    protected abstract fun drawVertices(buffer: VertexBuffer)
}
