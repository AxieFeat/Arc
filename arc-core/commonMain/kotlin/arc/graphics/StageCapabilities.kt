package arc.graphics

/**
 * Optional stages enabled for the current device generation.
 *
 * @property procedural Bufferless triangle lists and an initial or per-frame compute dispatch.
 * @property geometry Geometry stage after vertex processing.
 * @property tessellation Three-point patches with control and evaluation stages.
 * @property taskMesh Paired task and mesh stages.
 * @property storageTable Nonuniform indexing into a runtime array of storage buffers.
 * @property textureTable Nonuniform indexing into a runtime array of sampled images.
 * @property subgroupArithmetic Arithmetic reductions in a compute subgroup.
 * @property computeQueue Independent queue with a dependency on the fragment stage.
 * @property maxTaskGroups Maximum number of task groups in one linear dispatch.
 */
data class StageCapabilities(
    val procedural: Boolean = false,
    val geometry: Boolean = false,
    val tessellation: Boolean = false,
    val taskMesh: Boolean = false,
    val storageTable: Boolean = false,
    val textureTable: Boolean = false,
    val subgroupArithmetic: Boolean = false,
    val computeQueue: Boolean = false,
    val maxTaskGroups: Int = 0
)
