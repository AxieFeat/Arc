package arc.graphics

/**
 * Borrow one directional render target from a cube texture. The same face, mip and layer reuse
 * the same target as numeric [Subresource] access. An untouched face allocates nothing.
 * Faces may be independent targets; this does not create a native cube sampler.
 *
 * @param face Direction to render into.
 * @param mip Zero-based mip level.
 * @param layer Zero-based cube-array layer.
 * @return Target owned by this render texture. Do not close it separately.
 * @throws IllegalArgumentException If this is not a cube texture or the mip or layer is outside its description.
 * @throws IllegalStateException If this cube texture is already closed.
 */
fun RenderTexture.cubeFace(face: CubeMapFace, mip: Int = 0, layer: Int = 0): RenderTarget {
    require(description.cube) { "A cube face requires a cube texture" }
    return this[Subresource(face, mip, layer)]
}
