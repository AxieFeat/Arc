package arc.model

import arc.model.animation.Animation
import arc.model.cube.Cube
import arc.model.group.ElementGroup
import arc.model.texture.ModelTexture
import kotlin.math.abs

internal data class SimpleModel(
    override val cubes: List<Cube> = emptyList(),
    override val groups: List<ElementGroup> = emptyList(),
    override val animations: List<Animation> = emptyList(),
    override val texture: ModelTexture
) : Model {

    override fun hasNearFace(cube: Cube, face: Face): Boolean {
        if (cube.rotation.lengthSquared != 0f) return false

        val from = cube.from
        val to = cube.to

        for (other in cubes) {
            if (other === cube || other.rotation.lengthSquared != 0f) continue

            val oFrom = other.from
            val oTo = other.to

            when (face) {
                Face.NORTH -> {
                    if (abs(from.z - oTo.z) <= EPSILON &&
                        coveredBy(from.x, to.x, oFrom.x, oTo.x) &&
                        coveredBy(from.y, to.y, oFrom.y, oTo.y)
                    ) return true
                }

                Face.SOUTH -> {
                    if (abs(to.z - oFrom.z) <= EPSILON &&
                        coveredBy(from.x, to.x, oFrom.x, oTo.x) &&
                        coveredBy(from.y, to.y, oFrom.y, oTo.y)
                    ) return true
                }

                Face.WEST -> {
                    if (abs(from.x - oTo.x) <= EPSILON &&
                        coveredBy(from.z, to.z, oFrom.z, oTo.z) &&
                        coveredBy(from.y, to.y, oFrom.y, oTo.y)
                    ) return true
                }

                Face.EAST -> {
                    if (abs(to.x - oFrom.x) <= EPSILON &&
                        coveredBy(from.z, to.z, oFrom.z, oTo.z) &&
                        coveredBy(from.y, to.y, oFrom.y, oTo.y)
                    ) return true
                }

                Face.DOWN -> {
                    if (abs(from.y - oTo.y) <= EPSILON &&
                        coveredBy(from.x, to.x, oFrom.x, oTo.x) &&
                        coveredBy(from.z, to.z, oFrom.z, oTo.z)
                    ) return true
                }

                Face.UP -> {
                    if (abs(to.y - oFrom.y) <= EPSILON &&
                        coveredBy(from.x, to.x, oFrom.x, oTo.x) &&
                        coveredBy(from.z, to.z, oFrom.z, oTo.z)
                    ) return true
                }
            }
        }

        return false
    }

    private fun coveredBy(aMin: Float, aMax: Float, bMin: Float, bMax: Float): Boolean {
        return aMin >= bMin - EPSILON && aMax <= bMax + EPSILON
    }

    override fun greedy() {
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

    private companion object {

        const val EPSILON = 0.001f
    }
}
