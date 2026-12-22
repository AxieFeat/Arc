package arc.demo.world.block

import arc.model.Face
import arc.model.Model
import arc.model.animation.Animation
import arc.model.cube.Cube
import arc.model.group.ElementGroup
import arc.model.texture.ModelTexture

/**
 * A terrain placement shares a private, local-space template until an editable model element is requested.
 * The mesher only reads [geometry] and adds the offsets; it must never mutate template elements.
 */
internal class VoxelModel private constructor(
    private val template: Model,
    offsetX: Float,
    offsetY: Float,
    offsetZ: Float
) : Model {

    private var edited: Model? = null

    val geometry: Model get() = edited ?: template
    var offsetX = offsetX
        private set
    var offsetY = offsetY
        private set
    var offsetZ = offsetZ
        private set

    override val cubes: List<Cube> get() = editable().cubes
    override val groups: List<ElementGroup> get() = editable().groups
    override val animations: List<Animation> get() = editable().animations
    override val texture: ModelTexture get() = template.texture

    override fun copy(): Model = edited?.copy() ?: VoxelModel(template, offsetX, offsetY, offsetZ)

    override fun translate(offsetX: Float, offsetY: Float, offsetZ: Float) {
        val own = edited
        if (own == null) {
            this.offsetX += offsetX
            this.offsetY += offsetY
            this.offsetZ += offsetZ
        } else {
            own.translate(offsetX, offsetY, offsetZ)
        }
    }

    override fun hasNearFace(cube: Cube, face: Face): Boolean = editable().hasNearFace(cube, face)

    override fun greedy() {
        editable().greedy()
    }

    override fun reset() {
        editable().reset()
    }

    private fun editable(): Model {
        edited?.let { return it }
        val own = template.copy()
        own.translate(offsetX, offsetY, offsetZ)
        edited = own
        offsetX = 0f
        offsetY = 0f
        offsetZ = 0f
        return own
    }

    companion object {

        /** Takes one independent snapshot. All subsequent unedited placements share this geometry. */
        fun snapshot(model: Model): VoxelModel = VoxelModel(model.copy(), 0f, 0f, 0f)
    }
}
