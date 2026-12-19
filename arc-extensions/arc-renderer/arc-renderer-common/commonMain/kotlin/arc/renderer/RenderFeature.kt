package arc.renderer

import arc.graphics.GraphicsDevice

interface RenderFeature : AutoCloseable {

    fun initialize(device: GraphicsDevice) = Unit

    fun setup(graph: RenderGraphBuilder)

    fun prepare(frame: RenderFrame) = Unit

    override fun close() = Unit
}
