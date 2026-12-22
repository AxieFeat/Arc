package arc.model

import arc.model.cube.Cube
import arc.model.group.ElementGroup
import korlibs.math.geom.Vector3F

/** Builds group-local cubes before adding them to a model. */
class ModelGroupBuilder internal constructor() {

    internal val cubes = mutableListOf<Cube>()

    /**
     * Build a cube owned by this model and referenced by this group.
     * @param configure Bounds, rest rotation, faces and other cube properties.
     */
    fun cube(configure: @ModelDsl Cube.Builder.() -> Unit) {
        cubes.add(Cube.builder().apply(configure).build())
    }
}

/**
 * Build a flat, named animation target and its cubes. A throwing [configure] does not partially append to the model.
 *
 * @param name Name used by animation tracks.
 * @param pivot Group rotation and scaling pivot in model units.
 * @param configure Cubes that belong to this group.
 */
fun Model.Builder.group(name: String, pivot: Vector3F = Vector3F.ZERO, configure: @ModelDsl ModelGroupBuilder.() -> Unit) {
    val stage = ModelGroupBuilder().apply(configure)
    val group = ElementGroup.builder().setName(name).setPivot(pivot)
    for (cube in stage.cubes) {
        group.addCube(cube)
    }
    val built = group.build()
    for (cube in stage.cubes) {
        addCube(cube)
    }
    addGroup(built)
}
