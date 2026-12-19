package arc.graphics

import arc.util.pattern.Cleanable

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

/**
 * A mesh pipeline replaces vertex processing. Patch control and evaluation are inseparable.
 *
 * @property fragment Color output source.
 * @property vertex Vertex generation source for the ordinary path.
 * @property geometry Optional primitive expansion source.
 * @property control Patch tessellation factor source.
 * @property evaluation Patch interpolation source.
 * @property task Mesh work distribution source.
 * @property mesh Primitive generation source.
 */
data class SurfaceStages(
    val fragment: String,
    val vertex: String? = null,
    val geometry: String? = null,
    val control: String? = null,
    val evaluation: String? = null,
    val task: String? = null,
    val mesh: String? = null
) {

    init {
        require(fragment.isNotBlank())
        require(listOfNotNull(vertex, geometry, control, evaluation, task, mesh).none { it.isBlank() })
        require((vertex == null) != (mesh == null))
        require((task == null) == (mesh == null))
        require((control == null) == (evaluation == null))
        require(mesh == null || (geometry == null && control == null))
    }

    /** Reject unsupported stage combinations before allocating a pipeline. */
    fun validate(limits: StageCapabilities) {
        require(limits.procedural)
        require(geometry == null || limits.geometry)
        require(control == null || limits.tessellation)
        require(mesh == null || limits.taskMesh)
    }
}

/**
 * A compute dispatch initializes binding zero. The fragment stage reads that buffer
 * and a table of immutable storage buffers at binding one. Each entry contains 32-bit words.
 *
 * @property kernel Compute source that initializes all words read by the fragment shader.
 * @property words Number of 32-bit output elements.
 * @property groups Workgroups in the horizontal dimension.
 * @property table Initial contents of each descriptor in binding one.
 * @property separateQueue Submit the producer to a second queue.
 * @property textures Optional immutable array of nearest-filtered RGBA8 images at binding two.
 * @property parameterWords Number of 32-bit compute parameters. Zero selects one-time initialization.
 */
class SurfaceData(
    val kernel: String,
    val words: Int,
    val groups: Int,
    val table: List<IntArray>,
    val separateQueue: Boolean = false,
    val textures: List<RgbaImage> = emptyList(),
    val parameterWords: Int = 0
) {

    init {
        require(kernel.isNotBlank() && words in 1..Int.MAX_VALUE / Int.SIZE_BYTES && groups > 0)
        require(parameterWords in 0..Int.MAX_VALUE / Int.SIZE_BYTES)
        require(table.isNotEmpty() && table.none { it.isEmpty() })
    }
}

/** A device-owned procedural surface pipeline with an immutable material table. */
interface SurfaceProgram : ContextResource, Cleanable {

    /** Resident buffer and image allocations, excluding staging, pipelines and descriptor pools. */
    val allocatedBytes: Long?

    /** Run the dynamic producer once before the first draw of each frame. */
    fun update(parameters: IntArray)

    /** Draw [count] triangles, three-point patches or task workgroups. */
    fun draw(count: Int)
}
