package arc.vk.graphics

import arc.graphics.AbstractDrawer
import arc.graphics.GeometryDraw
import arc.graphics.vertex.VertexBuffer
import arc.vk.graphics.vertex.VkVertexBuffer
import arc.vk.shader.VkShaderInstance

internal class VkDrawer(private val owner: VkRenderContext) : AbstractDrawer(owner) {

    override fun drawGeometry(draw: GeometryDraw) {
        val current = owner.shader as? VkShaderInstance ?: error("Bind a Vulkan shader before drawing")
        if (owner.canDraw()) owner.encoder.draw(current.program, draw)
    }

    override fun drawVertices(buffer: VertexBuffer) {
        require(buffer is VkVertexBuffer) { "Vertex buffer belongs to a different backend" }
        val current = owner.shader as? VkShaderInstance ?: error("Bind a Vulkan shader before drawing")
        if (owner.canDraw()) {
            owner.encoder.draw(current.program, buffer)
            owner.device.statistics.recordDraw(1)
        }
    }
}
