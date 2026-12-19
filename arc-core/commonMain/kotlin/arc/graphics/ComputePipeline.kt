package arc.graphics

import arc.util.pattern.Cleanable

/**
 * A compiled kernel. Dispatch records dependencies in the current frame.
 */
interface ComputePipeline : Cleanable, ContextResource {

    /**
     * Bind resources and constants for this dispatch only. A zero group count records no work.
     *
     * @param resources Resources used by the operation.
     * @param groupsX Workgroup count along the X axis.
     * @param groupsY Workgroup count along the Y axis.
     * @param groupsZ Workgroup count along the Z axis.
     * @param constants Constant values consumed by the shader.
     */
    fun dispatch(
        resources: List<ComputeResource>,
        groupsX: Int,
        groupsY: Int = 1,
        groupsZ: Int = 1,
        constants: IntArray = intArrayOf()
    )
}
