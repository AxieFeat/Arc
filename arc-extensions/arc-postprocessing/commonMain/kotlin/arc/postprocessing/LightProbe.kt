package arc.postprocessing

import korlibs.math.geom.Vector3F

data class LightProbe(val irradiance: Vector3F, val center: Vector3F, val radius: Float)
