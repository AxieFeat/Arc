package arc.raytracing

import arc.DriverConfiguration
import arc.graphics.FeaturePolicy

/**
 * Opt in before device selection. A raster-only session requests neither feature.
 *
 * @param query Policy for inline ray queries.
 * @param pipeline Policy for the ray tracing pipeline.
 */
fun DriverConfiguration.rayTracing(
    query: FeaturePolicy = FeaturePolicy.AUTO,
    pipeline: FeaturePolicy = FeaturePolicy.DISABLED
) {
    feature("rayQuery", query) { it.rayQuery }
    feature("rayPipeline", pipeline) { it.rayPipeline }
}
