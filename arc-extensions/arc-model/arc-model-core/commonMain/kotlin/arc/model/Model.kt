package arc.model

import kotlin.jvm.JvmStatic
import arc.Arc.factory
import arc.model.animation.Animation
import arc.model.cube.Cube
import arc.model.group.ElementGroup
import arc.model.texture.ModelTexture
import arc.model.cube.CubeFace
import arc.util.pattern.Copyable
import arc.annotations.InternalApi

/**
 * This interface represents model in LWAM format.
 *
 * LWAM (Lightweight Arc Model) - its format of models, that based on BB Model format, but:
 *  * Any method for storaging, it can be binary file also.
 *  * Without unnecessary parameters, only those necessary for rendering.
 *  * Support colored lightning for cubes.
 *
 * General disadvantage - only one texture per model.
 *
 * Due to its advantages over BB Model, this format is more preferable for use,
 * and it is also very good for transferring over the network.
 */
interface Model : Copyable<Model> {

    /**
     * All cubes in this model.
     */
    val cubes: List<Cube>

    /**
     * All groups in this model.
     */
    val groups: List<ElementGroup>

    /**
     * All animations in this model.
     */
    val animations: List<Animation>

    /**
     * Texture of this model.
     */
    val texture: ModelTexture

    /**
     * Translate positions of all cubes in this model by offsets.
     *
     * @param offsetX X offset.
     * @param offsetY Y offset.
     * @param offsetZ Z offset.
     */
    fun translate(offsetX: Float, offsetY: Float, offsetZ: Float) {
        cubes.forEach { it.translate(offsetX, offsetY, offsetZ) }
    }

    /**
     * Test rest-space adjacency, without considering whether groups could move apart during animation.
     *
     * @param cube Cube for check.
     * @param face Face for check.
     *
     * @return `true` if a [face] of a [cube] has another face next to it that is larger or the same size. Otherwise, `false`.
     */
    fun hasNearFace(cube: Cube, face: Face): Boolean

    /**
     * Permanently remove occluded faces, except those with [CubeFace.isCullable] disabled. Run before uploading a model.
     * The simple provider only culls within the same group or within the ungrouped section: independent poses may expose
     * a seam later. Cubes instanced by several groups are kept conservatively. [hasNearFace] alone does not check this constraint.
     * The default uses the provider's rest-space query only when all cubes share one space; providers may refine it per section.
     */
    fun cullFaces() {
        if (!hasOneCullingSpace()) return
        cubes.forEach { cube ->
            cube.removeFaceIf {
                it.value.isCullable && hasNearFace(cube, it.key)
            }
        }
    }

    private fun hasOneCullingSpace(): Boolean {
        var owner: ElementGroup? = null
        for (group in groups) {
            if (group.cubes.isEmpty()) continue
            if (owner != null) return false
            owner = group
        }
        val grouped = owner?.cubes ?: return true
        return cubes.all { it.uuid in grouped }
    }

    /**
     * Use greedy meshing for this model. Not use after [cullFaces] function, model can be broken.
     *
     * This algorithm is slow, and we recommend use in once in startup.
     */
    fun greedy()

    /**
     * Reset model to init state.
     *
     * Example: Resetting model after animation.
     */
    fun reset()

    @InternalApi
    interface Builder : arc.util.pattern.Builder<Model> {

        fun addCube(vararg cube: Cube): Builder

        fun addGroup(vararg group: ElementGroup): Builder

        fun addAnimation(vararg animation: Animation): Builder

        fun setTexture(texture: ModelTexture): Builder
    }

    companion object {

        /**
         * Create new instance of [Model] via builder.
         *
         * @return New instance of [Builder].
         */
        @JvmStatic
        fun builder(): Builder {
            return factory<Builder>()
        }
    }
}
