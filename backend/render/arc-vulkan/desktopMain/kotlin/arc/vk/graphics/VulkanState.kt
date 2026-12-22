package arc.vk.graphics

import arc.graphics.BlendState
import arc.graphics.ColorWriteMask
import arc.graphics.CullMode
import arc.graphics.DepthState
import arc.graphics.RasterState
import arc.graphics.StencilState

internal data class VulkanState(
    val blend: BlendState = BlendState.DISABLED,
    val depth: DepthState = DepthState(writeEnabled = true),
    val cull: CullMode = CullMode.NONE,
    val raster: RasterState = RasterState(),
    val mask: ColorWriteMask = ColorWriteMask.ALL,
    val stencil: StencilState = StencilState()
) {

    private var normalized: VulkanState? = null

    // Dynamic stencil values must not produce a new key or pipeline per draw. State belongs to the render thread.
    fun pipelineState(): VulkanState {
        if (stencil.reference == 0 && stencil.compareMask == -1 && stencil.writeMask == -1) return this
        return normalized ?: copy(stencil = stencil.copy(reference = 0, compareMask = -1, writeMask = -1)).also { normalized = it }
    }
}
