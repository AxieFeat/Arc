package arc.graphics

/**
 * Storage for a collection of renderable views.
 * @property base Largest view.
 * @property levels Number of mip levels.
 * @property layers Number of layers.
 * @property cube Allocate six square faces per layer.
 */
data class TextureDescription(val base: Attachment, val levels: Int = 1, val layers: Int = 1, val cube: Boolean = false) {

    init {
        require(levels in 1..(Int.SIZE_BITS - maxOf(base.width, base.height).countLeadingZeroBits()))
        require(layers > 0 && (!cube || base.width == base.height))
    }

    /**
     * Validate and compute the actual dimensions of a view.
     *
     * @param key Layer, face and mip level to expose.
     *
     * @return View of the selected texture subresource.
     * @throws IllegalArgumentException If the layer, face or mip index is outside this description.
     */
    fun view(key: Subresource): Attachment {
        val faces = if (cube) CubeMapFace.entries.size else 1
        require(key.layer in 0 until layers) { "Texture layer ${key.layer} is outside 0 until $layers" }
        require(key.face in 0 until faces) { "Texture face ${key.face} is outside 0 until $faces" }
        require(key.mip in 0 until levels) { "Texture mip ${key.mip} is outside 0 until $levels" }
        return base.copy(width = maxOf(1, base.width shr key.mip), height = maxOf(1, base.height shr key.mip))
    }
}
