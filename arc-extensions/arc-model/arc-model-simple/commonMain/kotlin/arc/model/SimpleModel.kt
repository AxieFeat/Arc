package arc.model

import arc.model.animation.Animation
import arc.model.cube.Cube
import arc.model.group.ElementGroup
import arc.model.texture.ModelTexture

internal data class SimpleModel(
    override val cubes: List<Cube> = emptyList(),
    override val groups: List<ElementGroup> = emptyList(),
    override val animations: List<Animation> = emptyList(),
    override val texture: ModelTexture
) : Model {

    override fun hasNearFace(cube: Cube, face: Face): Boolean = hasNearFace(cube, face, cubes)

    override fun cullFaces() {
        for (section in cullingSections(cubes, groups)) {
            val index = FaceCoverageIndex.create(section)
            for (cube in section) {
                cube.removeFaceIf { (face, settings) ->
                    settings.isCullable && (index?.covers(cube, face) ?: hasNearFace(cube, face, section))
                }
            }
        }
    }

    override fun greedy() {
        // Geometry merging is not implemented by this provider.
    }

    override fun reset() {
        // TODO ? May be not need.
    }

    override fun copy(): Model {
        return SimpleModel(
            cubes.map { it.copy() },
            groups.map { it.copy() },
            animations.map { it.copy() },
            texture
        )
    }

    class Builder : Model.Builder {

        private val cubes = mutableListOf<Cube>()
        private val groups = mutableListOf<ElementGroup>()
        private val animations = mutableListOf<Animation>()

        private var texture: ModelTexture? = null

        override fun addCube(vararg cube: Cube): Model.Builder {
            this.cubes.addAll(cube)

            return this
        }

        override fun addGroup(vararg group: ElementGroup): Model.Builder {
            this.groups.addAll(group)

            return this
        }

        override fun addAnimation(vararg animation: Animation): Model.Builder {
            this.animations.addAll(animation)

            return this
        }

        override fun setTexture(texture: ModelTexture): Model.Builder {
            this.texture = texture

            return this
        }

        override fun build(): Model {
            val image = checkNotNull(texture) { "Can not build model, texture not set" }

            return SimpleModel(cubes.toList(), groups.toList(), animations.toList(), image)
        }
    }
}
