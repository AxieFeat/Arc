package arc.graphics

/**
 * Address one independently renderable view of an image.
 * @property mip Zero-based mip level.
 * @property layer Zero-based array layer.
 * @property face Cube face in +X, -X, +Y, -Y, +Z, -Z order.
 */
data class Subresource(val mip: Int = 0, val layer: Int = 0, val face: Int = 0)
