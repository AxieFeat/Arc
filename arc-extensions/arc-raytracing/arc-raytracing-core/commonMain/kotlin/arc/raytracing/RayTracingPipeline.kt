package arc.raytracing

import arc.graphics.GraphicsBuffer
import arc.graphics.StorageImage

interface RayTracingPipeline : AutoCloseable {

    val table: RayTracingShaderTable?

    /**
     * One scene, one output, and a persistent storage buffer for hits and history.
     *
     * @param scene Acceleration structure containing the scene geometry.
     * @param target Destination of the rendering operation.
     * @param storage Additional storage bound for ray dispatch.
     * @param parameters Values consumed by the current shader invocation.
     */
    fun traceRays(scene: RayTracingScene, target: StorageImage, storage: GraphicsBuffer, parameters: IntArray)
}
