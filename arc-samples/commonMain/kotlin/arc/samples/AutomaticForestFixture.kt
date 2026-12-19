package arc.samples

import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshBounds
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.util.Color
import korlibs.math.geom.Matrix4
import korlibs.math.geom.Vector3

internal fun GeometrySample.automaticForest() {
    AutomaticForestFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class AutomaticForestFixture(private val sample: GeometrySample) {

    private val renderer = sample.own(ForwardRenderer(sample.context, sample.embedded, sample.instancing))
    private val material = sample.own(Material.unlit())
    private val mesh = Mesh(
        listOf(sample.treeVertices(TREE_INDICES)),
        bounds = MeshBounds(Vector3(-1f, -1f, 0f), Vector3(1f, 1f, 0f))
    )
    private val count = 10_000
    private val matrices = Array(count, ::transform)
    private val colors = Array(count) { tint(it, true) }
    private var frameIndex = 0

    private val alpha = sample.own(Material.unlit(transparent = true))
    private val other = sample.own(Material.unlit(tint = Color.BLUE))

    fun verify() {
        val reference = frame(count)
        renderer.instancing = false
        check(reference.pixels.contentEquals(frame(count).pixels))
        renderer.instancing = sample.instancing
        if (sample.instancing) {
            frame(100_000)
            val slots = renderer.statistics.allocatedSlots
            frame(100_000)
            check(renderer.statistics.allocatedSlots == slots)
            sample.report["100k"] = "slots=$slots growths=${renderer.statistics.growths} draws=${renderer.statistics.draws}"
        }

        check(layers(false).pixels.contentEquals(layers(true).pixels))
    }

    private fun frame(n: Int) = sample.render("forest-${frameIndex++}-$n-${renderer.instancing}") {
        renderer.render {
            repeat(n) { draw(mesh, material, matrices[it % count], colors[it % count]) }
            draw(mesh, material, Matrix4.IDENTITY.translated(4f, 0f, 0f))
        }
        check(renderer.statistics.culled == 1)
        check(renderer.statistics.draws == if (renderer.instancing) 1 else n)
    }

    private fun layers(reverse: Boolean) = sample.render("layers-$reverse") {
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
        check(renderer.statistics.draws == if (sample.instancing) 4 else 5)
    }
}
