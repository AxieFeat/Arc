package arc.samples

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshProvider
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.renderer.Renderable
import korlibs.math.geom.Matrix4

internal fun GeometrySample.unlitModel() {
    UnlitModelFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class UnlitModelFixture(private val sample: GeometrySample) {

    private val renderer = sample.own(ForwardRenderer(sample.context, sample.embedded))
    private val cube = Mesh(sample.cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    private val material = sample.own(Material.unlit {
        texture = sample.device.createRgbaTexture(2, 3, ControlFrame(0).texture())
        ownsTexture = true
    })
    private val model = object : MeshProvider {

        override val meshes = listOf(cube)
    }
    private val overlay = sample.treeVertices(TREE_INDICES)
    private val shader = sample.shader(forestVertex(false), TREE_FRAGMENT)
    private val left = Matrix4.IDENTITY.translated(-0.5f, 0f, 0f)
    private val right = Matrix4.IDENTITY.translated(0.5f, 0f, 0f)

    fun verify() {
        check(runCatching { renderer.draw(cube, material) }.isFailure)
        check(runCatching {
            renderer.render {
                draw(model, material)
                error("Abort recording")
            }
        }.exceptionOrNull()?.message == "Abort recording")

        val image = frame(false)
        check(image.pixels.contentEquals(frame(true).pixels))
        check(image.argb(image.width / 4, image.height / 2) != 0xff000000.toInt())
        sample.report["sessions"] = "two cameras, mesh provider, direct draw, rollback"
    }

    private fun frame(dsl: Boolean) = sample.render("model-$dsl") {
        for (camera in listOf(left, right)) {
            if (dsl) renderer.render(camera) { draw(model, material) }
            else {
                renderer.begin(camera)
                renderer.draw(Renderable(cube, material))
                renderer.end()
            }
        }
        shader.bind()
        shader.setUniform("treeMatrix", Matrix4.IDENTITY.scaled(0.1f, 0.1f, 1f))
        shader.setUniform("treeColor", korlibs.math.geom.Vector4F(1f, 1f, 1f, 1f))
        sample.context.drawer.draw(overlay)
        shader.unbind()
    }
}
