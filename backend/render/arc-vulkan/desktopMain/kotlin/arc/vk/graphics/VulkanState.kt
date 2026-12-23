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

    // Keep an immutable fixed-state key per transition. Fixed states reuse themselves, and draws never allocate a key.
    private val normalized = if (stencil.reference != 0 || stencil.compareMask != -1 || stencil.writeMask != -1) {
        copy(stencil = stencil.copy(reference = 0, compareMask = -1, writeMask = -1))
    } else {
        null
    }

    fun pipelineState(): VulkanState = normalized ?: this
}
