package arc.renderer

import arc.DriverLifetime
import arc.graphics.Attachment
import arc.graphics.PixelFormat
import arc.graphics.RenderTarget

internal class GraphPlan(
    val passes: List<GraphPass>,
    graph: RenderGraphBuilder,
    createTarget: (Attachment) -> RenderTarget,
) : AutoCloseable {

    private class Slot(val spec: Attachment, val target: RenderTarget)

    private val owned = DriverLifetime()
    val resources = graph.imports.toMutableMap()
    val external = graph.external.toMap()
    var bytes = 0L
        private set

    init {
        try {
            allocate(graph.descriptions, createTarget)
        } catch (failure: Throwable) {
            runCatching { close() }.exceptionOrNull()?.let { failure.addSuppressed(it) }
            throw failure
        }
    }

    private fun allocate(descriptions: Map<String, Attachment>, createTarget: (Attachment) -> RenderTarget) {
        val lastRead = mutableMapOf<String, Int>()
        passes.forEachIndexed { index, pass ->
            for (input in pass.reads) {
                lastRead[input] = index
            }
        }

        val free = mutableMapOf<Attachment, ArrayDeque<Slot>>()
        val expires = arrayOfNulls<MutableList<Slot>>(passes.size)
        passes.forEachIndexed { index, pass ->
            val spec = descriptions[pass.output]
            if (spec != null) {
                val slot = free[spec]?.removeLastOrNull() ?: acquire(spec, createTarget)
                resources[pass.output] = slot.target
                val last = lastRead[pass.output] ?: index
                val group = expires[last] ?: mutableListOf<Slot>().also { expires[last] = it }
                group.add(slot)
            }

            // Inputs and output overlap throughout this pass. Reuse starts at the next pass.
            expires[index]?.forEach { slot -> free.getOrPut(slot.spec) { ArrayDeque() }.addLast(slot) }
            expires[index] = null
        }
    }

    private fun acquire(spec: Attachment, createTarget: (Attachment) -> RenderTarget): Slot {
        val slotBytes = spec.estimatedBytes()
        require(bytes <= Long.MAX_VALUE - slotBytes) { "Transient memory estimate exceeds Long range" }
        val slot = Slot(spec, owned.acquire { createTarget(spec) })
        bytes += slotBytes
        return slot
    }

    private fun Attachment.estimatedBytes(): Long {
        val colorBytes = if (format == PixelFormat.RGBA16F) 8 else 4
        val stride = colors.toLong() * colorBytes + if (depthStencil) 4 else 0
        val copies = if (samples == 1) 1L else samples.toLong() + 1
        val pixels = width.toLong() * height
        require(pixels <= Long.MAX_VALUE / stride / copies) { "Transient attachment exceeds Long range: $this" }
        return pixels * stride * copies
    }

    override fun close() {
        bytes = 0L
        owned.close()
    }
}
