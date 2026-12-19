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

    final override fun drawIndexedIndirect(mesh: Mesh, commands: IndexedCommands, instances: InstanceBuffer?) {
        val device = context.device
        val limits = device.capabilities.geometry
        require(mesh.indices != null && mesh.count > 0) { "Indirect draw requires indexed geometry" }
        require(commands.capacity <= limits.maxIndirectDraws) { "Indirect draw capacity exceeds device limit" }
        require(commands.arguments.buffer.device === device) { "Foreign argument buffer" }
        commands.arguments.buffer.requireInitialized(commands.arguments.offset, commands.bytes)
        commands.count?.let {
            require(limits.indirectCount && it.buffer.device === device) { "Unsupported indirect count buffer" }
            it.buffer.requireInitialized(it.offset, Int.SIZE_BYTES.toLong())
        }

        val command = GeometryDraw(mesh, MeshSection(0, mesh.count), instances, instances?.count ?: 1, 0, commands)
        command.validate(device)
        drawGeometry(command)
    }

    protected open fun drawGeometry(draw: GeometryDraw) {
        throw UnsupportedOperationException("Mesh drawing is unavailable")
    }

    protected abstract fun drawVertices(buffer: VertexBuffer)
}
