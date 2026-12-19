package arc.graphics

import arc.texture.Texture

/**
 * A writable two-dimensional RGBA8 image, also usable as a texture after dispatch.
 */
interface StorageImage : ComputeResource, Texture
