package arc.samples

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import arc.graphics.vertex.MeshProvider
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.renderer.Renderable
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3

@Suppress("MagicNumber")
internal fun GeometrySample.unlitModel() {
    val renderer = own(ForwardRenderer(context, embedded))
    val cube = Mesh(cubeVertices(IntArray(36) { it / 6 * 4 + FACE_INDICES[it % 6] }))
    val material = own(Material.unlit {
        texture = device.createRgbaTexture(2, 3, ControlFrame(0).texture())
        ownsTexture = true
    })
    val model = object : MeshProvider {
        override val meshes = listOf(cube)
    }
    val overlay = treeVertices(TREE_INDICES)
    val shader = shader(forestVertex(false), TREE_FRAGMENT)
    val left = Matrix4.IDENTITY.translated(-0.5f, 0f, 0f)
    val right = Matrix4.IDENTITY.translated(0.5f, 0f, 0f)
    check(runCatching { renderer.draw(cube, material) }.isFailure)
    check(runCatching {
        renderer.render {
            draw(model, material)
            error("Abort recording")
        }
    }.exceptionOrNull()?.message == "Abort recording")

    fun frame(dsl: Boolean) = render("model-$dsl") {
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
        context.drawer.draw(overlay)
        shader.unbind()
    }

    val image = frame(false)
    check(image.pixels.contentEquals(frame(true).pixels))
    check(image.argb(image.width / 4, image.height / 2) != 0xff000000.toInt())
    report["sessions"] = "two cameras, mesh provider, direct draw, rollback"
}

@Suppress("MagicNumber")
internal fun GeometrySample.automaticForest() {
    val renderer = own(ForwardRenderer(context, embedded, instancing))
    val material = own(Material.unlit())
    val mesh = Mesh(
        listOf(treeVertices(TREE_INDICES)),
        bounds = MeshBounds(Vector3(-1f, -1f, 0f), Vector3(1f, 1f, 0f))
    )
    val count = 10_000
    val matrices = Array(count, ::transform)
    val colors = Array(count) { tint(it, true) }
    var frameIndex = 0
    fun frame(n: Int) = render("forest-${frameIndex++}-$n-${renderer.instancing}") {
        renderer.render {
            repeat(n) { draw(mesh, material, matrices[it % count], colors[it % count]) }
            draw(mesh, material, Matrix4.IDENTITY.translated(4f, 0f, 0f))
        }
        check(renderer.statistics.culled == 1)
        check(renderer.statistics.draws == if (renderer.instancing) 1 else n)
    }

    val reference = frame(count)
    renderer.instancing = false
    check(reference.pixels.contentEquals(frame(count).pixels))
    renderer.instancing = instancing
    if (instancing) {
        frame(100_000)
        val slots = renderer.statistics.allocatedSlots
        frame(100_000)
        check(renderer.statistics.allocatedSlots == slots)
        report["100k"] = "slots=$slots growths=${renderer.statistics.growths} draws=${renderer.statistics.draws}"
    }

    val alpha = own(Material.unlit(transparent = true))
    val other = own(Material.unlit(tint = Color.BLUE))
    fun layers(reverse: Boolean) = render("layers-$reverse") {
        renderer.render {
            draw(mesh, material, transform(0))
            draw(mesh, other, transform(1))
            draw(mesh, material, transform(2).scaled(-1f, 1f, 1f))
            val near = Matrix4.IDENTITY.translated(0f, 0f, -0.5f)
            val far = Matrix4.IDENTITY.translated(0f, 0f, 0.5f)
            for (matrix in if (reverse) listOf(near, far) else listOf(far, near)) {
                val color = if (matrix === near) Color.of(0, 255, 0, 0.5) else Color.of(255, 0, 0, 0.5)
                draw(mesh, alpha, matrix, color)
            }
        }
        check(renderer.statistics.draws == if (instancing) 4 else 5)
    }
    check(layers(false).pixels.contentEquals(layers(true).pixels))
}
