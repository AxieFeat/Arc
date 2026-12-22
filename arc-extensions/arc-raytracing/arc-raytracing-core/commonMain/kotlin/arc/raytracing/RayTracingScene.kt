package arc.raytracing

import korlibs.math.geom.Matrix4

/**
 * Instance transforms and visibility masks for a set of traceable objects.
 */
interface RayTracingScene : AutoCloseable {

    /**
     * Place an instance in the scene.
     *
     * @param geometry Geometry prepared on the same device.
     * @param transform Finite invertible affine instance transform in world space.
     * @param id Instance identifier returned by intersections.
     * @param mask Visibility bits matched against the ray mask.
     *
     * @return An instance whose transform can be updated.
     */
    fun add(geometry: RayTracingGeometry, transform: Matrix4, id: Int, mask: Int = 255): RayTracingInstance

    /**
     * Remove an instance from the collection.
     *
     * @param instance Instance previously added to this scene.
     */
    fun remove(instance: RayTracingInstance)

    /**
     * Build the acceleration structure for the current instance collection.
     */
    fun build()

    /**
     * Apply pending changes before tracing the next batch of rays.
     */
    fun update()
}
