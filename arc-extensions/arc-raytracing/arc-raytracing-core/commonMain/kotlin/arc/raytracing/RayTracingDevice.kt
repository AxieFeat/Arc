package arc.raytracing

import arc.graphics.vertex.Mesh

/**
 * Creates ray tracing resources on one graphics device.
 */
interface RayTracingDevice : AutoCloseable {

    /**
     * Features and limits exposed by this device.
     */
    val capabilities: RayTracingCapabilities

    /**
     * Geometry builds, updates and allocation counters.
     */
    val stats: RayTracingStats

    /**
     * Prepare geometry for one or more scene instances.
     *
     * @param mesh Mesh with ray tracing input buffers.
     * @param usage Expected frequency of geometry changes.
     *
     * @return Geometry owned by this device.
     */
    fun createGeometry(mesh: Mesh, usage: GeometryUsage = GeometryUsage.STATIC): RayTracingGeometry

    /**
     * Create an empty instance collection.
     *
     * @return A scene ready to accept geometry.
     */
    fun createScene(): RayTracingScene

    /**
     * Prepare a program that issues inline ray queries.
     *
     * @param source Query program accepted by the selected driver.
     *
     * @return A query pipeline.
     */
    fun createQuery(source: String): RayTracingPipeline

    /**
     * Create a pipeline with dedicated ray tracing stages.
     *
     * @param description Stage programs and pipeline configuration.
     *
     * @return The compiled pipeline.
     */
    fun createPipeline(description: RayTracingPipelineDescription): RayTracingPipeline
}
