package arc.graphics

/**
 * Address one independently renderable view of an image.
 * @property mip Zero-based mip level.
 * @property layer Zero-based array layer.
 * @property face Zero for a two-dimensional view, or the [CubeMapFace.index] for a cube view.
 */
data class Subresource(val mip: Int = 0, val layer: Int = 0, val face: Int = 0) {

    /**
     * Address a cube face by direction. This key compares equal to the corresponding numeric key.
     * Mip and layer bounds are checked by the texture whose view is requested.
     *
     * @param face Cube-map direction to address.
     * @param mip Zero-based mip level.
     * @param layer Zero-based array layer.
     */
    constructor(face: CubeMapFace, mip: Int = 0, layer: Int = 0) : this(mip, layer, face.index)
}
