package arc.model.cube

import arc.math.AABB
import arc.graphics.ModelBounds
import arc.model.animation.ModelPose
import korlibs.math.geom.Matrix4
import arc.model.Face
import arc.util.Color
import korlibs.math.geom.Vector3F
import kotlin.uuid.Uuid

@Suppress("DataClassShouldBeImmutable") // Cube.translate and culling are mutable; retain the provider's established data-class copy/equality.
internal data class SimpleCube(
    override val uuid: Uuid = Uuid.random(),
    override var from: Vector3F = Vector3F(0f, 0f, 0f),
    override var to: Vector3F = Vector3F(0f, 0f, 0f),
    override var pivot: Vector3F = Vector3F(0f, 0f, 0f),
    override val rotation: Vector3F = Vector3F(0f, 0f, 0f),
    override val lightLevel: Byte = 0,
    override val lightColor: Color = Color.of(),
    override val faces: MutableMap<Face, CubeFace> = mutableMapOf(),
) : Cube {

    override var aabb: AABB = bounds(from, to, pivot)
        private set

    override fun translate(offsetX: Float, offsetY: Float, offsetZ: Float) {
        require(offsetX.isFinite() && offsetY.isFinite() && offsetZ.isFinite()) { "Nonfinite cube translation" }
        val min = Vector3F(from.x + offsetX, from.y + offsetY, from.z + offsetZ)
        val max = Vector3F(to.x + offsetX, to.y + offsetY, to.z + offsetZ)

        val moved = Vector3F(pivot.x + offsetX, pivot.y + offsetY, pivot.z + offsetZ)
        aabb = bounds(min, max, moved)
        from = min
        to = max
        pivot = moved
    }

    private fun bounds(min: Vector3F, max: Vector3F, pivot: Vector3F): AABB {
        val ordered = min.x <= max.x && min.y <= max.y && min.z <= max.z
        if (rotation == Vector3F.ZERO && ordered) return AABB.of(min, max)
        val bounds = ModelBounds()
        bounds.include(min, max, ModelPose(rotation = rotation).matrix(pivot))
        return bounds.finish(Matrix4.IDENTITY)
    }

    override fun removeFaceIf(filter: (Map.Entry<Face, CubeFace>) -> Boolean) {
        val iterator = faces.entries.iterator()
        while (iterator.hasNext()) {
            if (filter(iterator.next())) iterator.remove()
        }
    }

    override fun copy(): Cube {
        return SimpleCube(
            uuid,
            from,
            to,
            pivot,
            rotation,
            lightLevel,
            lightColor.copy(),
            faces.toMutableMap()
        )
    }

    class Builder : Cube.Builder {

        private var uuid = Uuid.random()
        private var from = Vector3F(0f, 0f, 0f)
        private var to = Vector3F(0f, 0f, 0f)
        private var pivot = Vector3F(0f, 0f, 0f)
        private var rotation = Vector3F(0f, 0f, 0f)
        private var lightLevel: Byte = 0
        private var lightColor: Color = Color.of()
        private val faces = mutableMapOf<Face, CubeFace>()

        override fun setUUID(uuid: Uuid): Cube.Builder {
            this.uuid = uuid

            return this
        }

        override fun setFrom(from: Vector3F): Cube.Builder {
            this.from = from
            return this
        }

        override fun setTo(to: Vector3F): Cube.Builder {
            this.to = to
            return this
        }

        override fun setPivot(pivot: Vector3F): Cube.Builder {
            this.pivot = pivot
            return this
        }

        override fun setRotation(rotation: Vector3F): Cube.Builder {
            this.rotation = rotation
            return this
        }

        override fun setLightLevel(lightLevel: Byte): Cube.Builder {
            this.lightLevel = lightLevel
            return this
        }

        override fun setLightColor(lightColor: Color): Cube.Builder {
            this.lightColor = lightColor
            return this
        }

        override fun addFace(face: Face, cubeFace: CubeFace): Cube.Builder {
            faces[face] = cubeFace
            return this
        }

        override fun build(): Cube {
            return SimpleCube(uuid, from, to, pivot, rotation, lightLevel, lightColor, faces.toMutableMap())
        }
    }
}
