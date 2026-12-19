package arc.raytracing

import arc.DriverConfiguration
import arc.graphics.FeaturePolicy

/** Opt in before device selection. A raster-only session requests neither feature. */
fun DriverConfiguration.rayTracing(
    query: FeaturePolicy = FeaturePolicy.AUTO,
    pipeline: FeaturePolicy = FeaturePolicy.DISABLED
) {
    feature("rayQuery", query) { it.rayQuery }
    feature("rayPipeline", pipeline) { it.rayPipeline }
}
