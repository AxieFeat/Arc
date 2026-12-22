package arc.model

import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.model.texture.ModelTexture

/** Limits implicit receivers to the current model, cube or face builder. */
@DslMarker
@Target(AnnotationTarget.TYPE)
@Retention(AnnotationRetention.BINARY)
annotation class ModelDsl

/**
 * Builds a local-space model using the installed model provider.
 *
 * @param texture Image shared by the model's faces.
 * @param configure Geometry, groups and animations to add to the model.
 * @return The completed model. Later changes to its cubes affect this instance.
 */
fun model(texture: ModelTexture, configure: @ModelDsl Model.Builder.() -> Unit): Model =
    Model.builder().setTexture(texture).apply(configure).build()

/**
 * Builds one cube and appends it to this model.
 *
 * @param configure Bounds, faces and other cube properties.
 */
fun Model.Builder.cube(configure: @ModelDsl Cube.Builder.() -> Unit) {
    addCube(Cube.builder().apply(configure).build())
}

/**
 * Applies the same immutable face description to [directions], or to all six sides when none are specified.
 *
 * @param directions Sides of this cube to set. Later calls may override individual sides.
 * @param configure Texture coordinates in pixels, rotation and culling settings.
 */
fun Cube.Builder.faces(vararg directions: Face, configure: @ModelDsl CubeFace.Builder.() -> Unit) {
    val region = CubeFace.builder().apply(configure).build()
    if (directions.isEmpty()) {
        for (face in Face.entries) {
            addFace(face, region)
        }
    } else {
        for (face in directions) {
            addFace(face, region)
        }
    }
}
