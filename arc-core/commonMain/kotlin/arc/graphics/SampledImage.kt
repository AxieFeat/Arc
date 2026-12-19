package arc.graphics

import arc.texture.Texture

/**
 * A texture sampled by a kernel. The sampler is borrowed for this dispatch.
 */
class SampledImage(
    /**
     * Read-only color or depth view.
     */
    val texture: Texture,
    /**
     * Explicit sampling state. Depth views require nearest sampling.
     */
    val sampler: TextureSampler
) : ComputeResource
