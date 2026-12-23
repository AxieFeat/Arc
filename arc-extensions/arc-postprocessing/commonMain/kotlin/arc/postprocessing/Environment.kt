package arc.postprocessing

import arc.texture.Texture

/**
 * Borrow linear, prefiltered environment maps and baked diffuse irradiance.
 * The screen-space passes use orthographic camera space, in [-1, 1].
 */
data class Environment(
    val sky: Texture,
    val reflection: ReflectionProbe,
    val light: LightProbe,
    val baked: Texture
)
