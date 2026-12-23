package arc.graphics

/**
 * Sampling and addressing for a two-dimensional texture.
 * @property filtering Filter used for both minification and magnification.
 * @property repeat Repeat the texture outside the unit square. Otherwise clamp to edge.
 */
data class SamplerDescription(val filtering: TextureSampling = TextureSampling.LINEAR, val repeat: Boolean = false)
