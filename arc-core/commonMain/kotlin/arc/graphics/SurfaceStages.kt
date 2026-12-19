package arc.graphics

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

    /**
     * Reject unsupported stage combinations before allocating a pipeline.
     *
     * @param limits Device limits against which to validate the request.
     */
    fun validate(limits: StageCapabilities) {
        require(limits.procedural)
        require(geometry == null || limits.geometry)
        require(control == null || limits.tessellation)
        require(mesh == null || limits.taskMesh)
    }
}
