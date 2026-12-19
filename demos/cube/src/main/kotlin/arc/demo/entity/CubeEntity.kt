package arc.demo.entity

import arc.Application
import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.shader.ShaderInstance
import arc.texture.TextureAtlas
import korlibs.math.geom.Matrix4
import korlibs.math.geom.degrees

class CubeEntity(
    private val application: Application,
    private val atlas: TextureAtlas,
    vertexFormat: VertexFormat,
) : AutoCloseable {

    private val positions = floatArrayOf(
        -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f, 0.5f, 0.5f, -0.5f, 0.5f, 0.5f,
        -0.5f, -0.5f, -0.5f, 0.5f, -0.5f, -0.5f, 0.5f, 0.5f, -0.5f, -0.5f, 0.5f, -0.5f
    )
    private val indices = intArrayOf(
        0, 1, 2, 2, 3, 0, 5, 4, 7, 7, 6, 5, 4, 0, 3, 3, 7, 4,
        1, 5, 6, 6, 2, 1, 3, 2, 6, 6, 7, 3, 4, 5, 1, 1, 0, 4
    )
    private val uvPattern = arrayOf(
        intArrayOf(3, 2, 1, 1, 0, 3),
        intArrayOf(0, 1, 2, 2, 3, 0)
    )

    private var cubeMatrix = Matrix4()

    private val vertexBuffer = application.renderContext.drawer.begin(DrawerMode.TRIANGLES, vertexFormat, 200).use { buffer ->
        for (i in indices.indices step 6) {
            val face = i / 6
            val order = uvPattern[if (face < 4) 0 else 1]

            // The grass atlas contains sides and dirt on the first row, grass on the second.
            val left = if (face == 5) 0.5f else 0f
            val top = if (face == 4) 0.5f else 0f
            val insetU = 0.5f / atlas.width
            val insetV = 0.5f / atlas.height
            val u0 = left + insetU
            val v0 = top + insetV
            val u1 = left + 0.5f - insetU
            val v1 = top + 0.5f - insetV
            val uv = floatArrayOf(u0, v0, u1, v0, u1, v1, u0, v1)

            repeat(6) { j ->
                buffer.addVertex(
                    positions[indices[i + j] * 3],
                    positions[indices[i + j] * 3 + 1],
                    positions[indices[i + j] * 3 + 2]
                ).setTexture(uv[order[j] * 2], uv[order[j] * 2 + 1])
            }
        }

        buffer.build()
    }

    fun render(shader: ShaderInstance) {
        shader.bind()
        atlas.bind()

        application.renderContext.enableDepthTest()
        application.renderContext.drawer.draw(cubeMatrix, vertexBuffer)
        application.renderContext.disableDepthTest()

        atlas.unbind()
        shader.unbind()
    }

    override fun close() {
        vertexBuffer.cleanup()
    }

    fun rotate(x: Float, y: Float, z: Float) {
        cubeMatrix = Matrix4().rotated(x.degrees, y.degrees, z.degrees)
    }

    fun setPosition(x: Float, y: Float, z: Float) {
        cubeMatrix = cubeMatrix.translated(x, y, z)
    }

    fun setScale(x: Float, y: Float = x, z: Float = x) {
        cubeMatrix = cubeMatrix.scaled(x, y, z)
    }
}
