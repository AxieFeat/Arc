package arc.renderer

import arc.graphics.Attachment
import arc.graphics.GraphicsDevice
import arc.graphics.PixelFormat
import arc.graphics.RenderTarget

internal class GraphPlan(val passes: List<GraphPass>, graph: RenderGraphBuilder, device: GraphicsDevice) : AutoCloseable {

    private class Slot(val spec: Attachment, val target: RenderTarget, var last: Int)

    private val pool = mutableListOf<Slot>()
    val resources = graph.imports.toMutableMap()
    val external = graph.external.toMap()
    val bytes get() = pool.sumOf {
        val color = if (it.spec.format == PixelFormat.RGBA16F) 8 else 4
        val stride = it.spec.colors * color + if (it.spec.depthStencil) 4 else 0
        val copies = if (it.spec.samples == 1) 1 else it.spec.samples + 1
        it.spec.width.toLong() * it.spec.height * stride * copies
    }

    init {
        try {
            passes.forEachIndexed { index, pass ->
                val spec = graph.descriptions[pass.output] ?: return@forEachIndexed
                val last = maxOf(index, passes.indexOfLast { pass.output in it.reads })
                val slot = pool.firstOrNull { it.spec == spec && it.last < index }
                    ?: Slot(spec, device.createRenderTarget(spec), last).also { pool.add(it) }
                slot.last = last
                resources[pass.output] = slot.target
            }
        } catch (failure: Throwable) {
            close()
            throw failure
        }
    }

    override fun close() {
        pool.forEach { it.target.cleanup() }
        pool.clear()
    }
}
