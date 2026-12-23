package arc.postprocessing

import arc.texture.Texture
import korlibs.math.geom.Vector3F

data class ReflectionProbe(val radiance: Texture, val center: Vector3F, val radius: Float)
