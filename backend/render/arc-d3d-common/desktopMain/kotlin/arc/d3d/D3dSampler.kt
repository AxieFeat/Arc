package arc.d3d

import arc.graphics.TextureSampler
import arc.graphics.TextureSampling

internal class D3dSampler(val context: D3dContext, val sampling: TextureSampling) : TextureSampler {

    override val resourceGeneration = context.resourceGeneration
    var closed = false
        private set

    override fun cleanup() {
        closed = true
    }
}
