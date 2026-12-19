package arc.graphics

import arc.util.pattern.Cleanable

/**
 * A device-owned procedural surface pipeline with an immutable material table.
 */
interface SurfaceProgram : ContextResource, Cleanable {

    /**
     * Resident buffer and image allocations, excluding staging, pipelines and descriptor pools.
     */
    val allocatedBytes: Long?

    /**
     * Run the dynamic producer once before the first draw of each frame.
     *
     * @param parameters Values consumed by the current shader invocation.
     */
    fun update(parameters: IntArray)

    /**
     * Draw [count] triangles, three-point patches or task workgroups.
     *
     * @param count Number of elements to draw.
     */
    fun draw(count: Int)
}
