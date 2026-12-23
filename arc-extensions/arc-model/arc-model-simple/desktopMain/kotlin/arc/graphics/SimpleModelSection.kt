package arc.graphics

import arc.graphics.vertex.MeshBounds
import arc.graphics.vertex.VertexBuffer
import arc.graphics.vertex.VertexConsumer
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.model.Face
import arc.model.animation.AnimationClip
import arc.model.animation.ModelPose
import arc.model.cube.Cube
import arc.model.cube.FaceUvRotation
import arc.texture.TextureAtlas
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3F

internal class SimpleModelSection(
    private val drawer: Drawer,
    private val groupName: String?,
    atlas: TextureAtlas?,
    private val pivot: Vector3F,
    private val section: List<Cube>,
    faceCount: Long
) {

    private val boxes = section.map(ModelBounds::Box)
    private var pose = ModelPose.REST
    private var local = Matrix4.IDENTITY
    private var cachedRoot: Matrix4? = null
    private var world = Matrix4.IDENTITY

    private var currentAnimation: SimpleAnimationProcessor? = null

    var authoredBounds: MeshBounds? = null
        private set

    val buffer = if (faceCount > 0L) upload(checkNotNull(atlas), faceCount) else null

    fun tick(delta: Float): Boolean {
        val player = currentAnimation ?: return false
        return player.update(delta) && apply(player.pose)
    }

    fun render(root: Matrix4) {
        val vertices = buffer ?: return
        drawer.draw(world(root), vertices)
    }

    fun includeBounds(bounds: ModelBounds, root: Matrix4) {
        val transform = world(root)
        for (box in boxes) {
            bounds.include(box, transform)
        }
    }

    fun playAnimation(clip: AnimationClip): Boolean {
        val target = groupName ?: return false
        if (target !in clip.targets) return false
        val player = SimpleAnimationProcessor(clip, target)
        currentAnimation = player
        return apply(player.pose)
    }

    fun stopAnimation(name: String): Boolean {
        if (currentAnimation?.name != name) return false
        currentAnimation = null
        return apply(ModelPose.REST)
    }

    private fun apply(next: ModelPose): Boolean {
        if (next == pose) return false
        pose = next
        local = next.matrix(pivot)
        cachedRoot = null
        return true
    }

    fun world(root: Matrix4): Matrix4 {
        if (cachedRoot !== root) {
            world = if (local === Matrix4.IDENTITY) root else root * local
            cachedRoot = root
        }
        return world
    }

    private fun upload(atlas: TextureAtlas, faces: Long): VertexBuffer {
        val vertexFormat = VertexFormat.builder()
            .add(VertexFormatElement.POSITION)
            .add(VertexFormatElement.UV)
            .add(VertexFormatElement.COLOR)
            .build()
        val wordsPerFace = TRIANGLE.size.toLong() * vertexFormat.nextOffset / Float.SIZE_BYTES
        require(faces <= Int.MAX_VALUE / Float.SIZE_BYTES / wordsPerFace) { "Model section is too large" }
        val writer = drawer.begin(DrawerMode.TRIANGLES, vertexFormat, maxOf(1, (faces * wordsPerFace).toInt()))
        return writer.buildAndClose {
            writeGeometry(this, atlas)
            authoredBounds = writer.packedMeshBounds()
        }
    }

    private fun writeGeometry(buffer: VertexConsumer, atlas: TextureAtlas) {
        section.forEachIndexed { cubeIndex, cube ->
            val transform = boxes[cubeIndex].transform
            for ((face, settings) in cube.faces) {
                val corners = CORNERS.getValue(face)
                val turns = FaceUvRotation.fromDegrees(settings.rotation).quarterTurns
                val uMin = settings.uvMin.x.toFloat() / atlas.width
                val uMax = settings.uvMax.x.toFloat() / atlas.width
                val vMin = settings.uvMin.y.toFloat() / atlas.height
                val vMax = settings.uvMax.y.toFloat() / atlas.height
                for (index in TRIANGLE) {
                    val corner = corners[index]
                    val x = if (corner and 1 == 0) cube.from.x else cube.to.x
                    val y = if (corner and 2 == 0) cube.from.y else cube.to.y
                    val z = if (corner and 4 == 0) cube.from.z else cube.to.z
                    val vertex = if (transform == null) buffer.addVertex(x, y, z) else buffer.addVertex(transform, x, y, z)
                    val uvCorner = (index - turns) and 3
                    vertex.setTexture(if (uvCorner < 2) uMin else uMax, if (uvCorner == 0 || uvCorner == 3) vMax else vMin).setColor(Color.WHITE)
                }
            }
        }
    }

    private companion object {

        private val TRIANGLE = intArrayOf(0, 1, 2, 2, 3, 0)

        // Bits 0, 1 and 2 select the upper X, Y and Z ordinate, respectively. Entries preserve each face's winding and UV order.
        @Suppress("MagicNumber")
        private val CORNERS = mapOf(
            Face.UP to intArrayOf(2, 6, 7, 3),
            Face.DOWN to intArrayOf(4, 0, 1, 5),
            Face.NORTH to intArrayOf(0, 2, 3, 1),
            Face.SOUTH to intArrayOf(5, 7, 6, 4),
            Face.WEST to intArrayOf(4, 6, 2, 0),
            Face.EAST to intArrayOf(1, 3, 7, 5)
        )
    }
}
