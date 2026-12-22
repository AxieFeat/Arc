package arc.d3d

import arc.graphics.AbstractDrawer
import arc.graphics.BufferRange
import arc.graphics.CullMode
import arc.graphics.DrawerMode
import arc.graphics.GeometryDraw
import arc.graphics.PixelRect
import arc.graphics.TextureSampling
import arc.graphics.vertex.VertexAttribute
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import arc.graphics.vertex.VertexType

@Suppress("MagicNumber") // Numeric slots match the Direct3D bridge and shader layout.
internal class D3dDrawer(private val context: D3dContext) : AbstractDrawer(context) {

    private val packet = IntArray(30)
    private val layouts = mutableMapOf<VertexLayout, IntArray>()

    override fun drawVertices(buffer: VertexBuffer) {
        throw UnsupportedOperationException("Use a vertex view from the Direct3D device")
    }

    override fun drawGeometry(draw: GeometryDraw) {
        context.checkFrame()
        val state = context.state
        val mode = draw.mesh.mode
        val lines = mode == DrawerMode.LINES || mode == DrawerMode.LINE_STRIP
        val culled = !lines && state.cull == CullMode.FRONT_AND_BACK
        if (culled || state.scissor?.isEmpty == true || state.viewport?.isEmpty == true) return
        packet[29] = when (mode) {
            DrawerMode.LINES -> 2
            DrawerMode.LINE_STRIP -> 3
            DrawerMode.TRIANGLES -> 4
            DrawerMode.TRIANGLE_STRIP -> 5
            DrawerMode.TRIANGLE_FAN -> throw UnsupportedOperationException("Direct3D has no triangle fan topology")
        }
        val shader = context.shader
        shader.checkCompiled()

        pipeline(state, shader, if (lines) CullMode.NONE else state.cull)
        geometry(draw)
        viewport(state)
        packet[27] = draw.indirect?.arguments.id()
        packet[28] = draw.indirect?.arguments?.offset?.toInt() ?: 0

        val layout = layouts.getOrPut(draw.layout) { layout(draw.layout) }
        context.bridge.draw(packet, layout, shader.words)
        context.device.statistics.recordDraw(draw.count)
    }

    private fun pipeline(state: D3dState, shader: D3dShader, cull: CullMode) {
        val texture = state.texture
        check(texture == null || texture.id != 0 && texture !== state.target?.colorTexture) { "Invalid or conflicting texture" }
        check(state.sampler?.closed != true)

        // Offscreen attachments share the lower-left UV convention used by the other drivers.
        shader.words[shader.words.lastIndex] = if (state.target == null) 1f else -1f
        packet[0] = shader.id
        packet[1] = state.target?.colorTexture?.id ?: 0
        packet[2] = texture?.id ?: 0
        packet[3] = if (state.sampler?.sampling == TextureSampling.NEAREST) 0 else 1
        packet[4] = cull.ordinal or (if (state.depth.testEnabled) 4 else 0) or
                (if (state.depth.writeEnabled) 8 else 0) or (if (state.blend) 16 else 0) or (state.mask shl 5) or
                (if (state.target == null) 0 else 512) or (state.depth.comparison.ordinal shl 10)
    }

    private fun VertexBuffer.view(): VertexBufferView {
        require(this is VertexBufferView) { "Use vertex views from the Direct3D device" }
        return this
    }

    private fun geometry(draw: GeometryDraw) {
        val vertex = draw.mesh.vertices.first().view()
        val second = draw.mesh.vertices.getOrNull(1)?.view()
        val index = draw.mesh.indices
        val secondRange = second?.range ?: draw.instances?.range
        val secondFormat = second?.format ?: draw.instances?.format
        packet[5] = vertex.range.id()
        packet[6] = vertex.range.offset.toInt()
        packet[7] = vertex.format.nextOffset
        packet[8] = secondRange.id()
        packet[9] = secondRange?.offset?.toInt() ?: 0
        packet[10] = secondFormat?.nextOffset ?: 0
        packet[11] = index?.range.id()
        packet[12] = if (draw.indirect == null) draw.indexOffset.toInt() else requireNotNull(index).range.offset.toInt()
        packet[13] = index?.type?.bytes ?: 0
        packet[14] = draw.section.first
        packet[15] = draw.section.count
        packet[16] = index?.baseVertex ?: 0
        packet[17] = draw.count
        packet[18] = draw.firstInstance
    }

    private fun viewport(state: D3dState) {
        val width = state.target?.width ?: context.width
        val height = state.target?.height ?: context.height
        val viewport = state.viewport
        packet[19] = viewport?.x ?: 0
        packet[20] = when {
            viewport == null -> 0
            state.target == null -> height - viewport.y - viewport.height
            else -> viewport.y
        }
        packet[21] = viewport?.width ?: width
        packet[22] = viewport?.height ?: height
        clip(state.scissor, width, height, state.target != null)
    }

    private fun clip(scissor: PixelRect?, width: Int, height: Int, offscreen: Boolean) {
        val left = scissor?.x ?: 0
        val top = when {
            scissor == null -> 0
            !offscreen -> height - scissor.y - scissor.height
            else -> scissor.y
        }
        packet[23] = left
        packet[24] = top
        packet[25] = left + (scissor?.width ?: width)
        packet[26] = top + (scissor?.height ?: height)
    }

    private fun BufferRange?.id() = if (this == null) 0 else (buffer as D3dBuffer).id

    private fun layout(layout: VertexLayout): IntArray {
        val result = IntArray(layout.streams.sumOf { it.attributes.size } * ATTRIBUTE_WORDS)
        var index = 0
        layout.streams.forEachIndexed { stream, binding ->
            for (input in binding.attributes) {
                result[index++] = input.location
                result[index++] = stream
                result[index++] = input.offset
                result[index++] = input.format()
                result[index++] = if (binding.rate == VertexInputRate.INSTANCE) 1 else 0
            }
        }
        return result
    }

    // DXGI_FORMAT values for one through four components.
    private fun VertexAttribute.format(): Int {
        val components = if (padded) 4 else count
        val values = when (type) {
            VertexType.FLOAT -> intArrayOf(41, 16, 6, 2)
            VertexType.UINT -> intArrayOf(42, 17, 7, 3)
            VertexType.INT -> intArrayOf(43, 18, 8, 4)
            VertexType.BYTE -> intArrayOf(63, 51, 0, 31)
            VertexType.UBYTE -> intArrayOf(61, 49, 0, 28)
            else -> error("Unsupported Direct3D vertex encoding $type")
        }
        return values[components - 1].also { require(it != 0) { "Pad three byte attributes to four bytes" } }
    }

    private companion object {

        const val ATTRIBUTE_WORDS = 5
    }
}
