package arc.samples

import arc.graphics.vertex.Mesh
import arc.renderer.ForwardRenderer
import arc.renderer.Material
import arc.renderer.VertexArena
import arc.util.Color
import kotlin.time.TimeSource

internal fun GeometrySample.chunkBoundary() {
    ChunkFixture(this).verify()
}

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
private class ChunkFixture(private val sample: GeometrySample) {

    private val renderer = sample.own(ForwardRenderer(sample.context, sample.embedded, sample.instancing))
    private val arena = sample.own(VertexArena(sample.device))
    private val soil = sample.own(Material.unlit(tint = Color.of(127, 89, 49)))
    private val grass = sample.own(Material.unlit(tint = Color.of(36, 166, 51)))
    private val blade = Mesh(sample.treeVertices(TREE_INDICES))
    private val west = SectionSample(0)
    private val east = SectionSample(16)
    private val sections = listOf(west, east)
    private val start = TimeSource.Monotonic.markNow()

    fun verify() {
        try {
            capture("missing", true, loaded = false)
            val missing = west.faces
            val reference = capture("unit", false)
            check(west.faces == missing - 16)
            val faces = west.faces + east.faces
            val referenceTriangles = (west.quads + east.quads) * 2
            val merged = capture("merged", true)
            val triangles = (west.quads + east.quads) * 2
            check(triangles < referenceTriangles)
            check(reference.pixels.contentEquals(merged.pixels))
            val before = TimeSource.Monotonic.markNow()
            val removed = capture("removed", true, removed = true)
            check(!merged.pixels.contentEquals(removed.pixels))
            check(west.faces + east.faces == faces + 3)
            check(capture("restored", true).pixels.contentEquals(merged.pixels))
            sample.report["editWithCapture"] = before.elapsedNow().toString()
            sample.report["topTriangles"] = "$referenceTriangles -> $triangles"
            sample.report["pageBytes"] = arena.allocatedBytes.toString()
            sample.report["total"] = start.elapsedNow().toString()
        } finally {
            sections.forEach { it.lease?.close() }
        }
    }

    private fun capture(name: String, merge: Boolean, loaded: Boolean = true, removed: Boolean = false) = sample.render(name) {
        renderer.render {
            for (section in sections) {
                if (!loaded && section === east) continue
                section.rebuild(sample, arena, merge, loaded, removed)
                draw(Mesh(checkNotNull(section.lease).vertices), soil)
                for (matrix in section.vegetation) {
                    draw(blade, grass, matrix)
                }
            }
        }
        sample.report["$name-draws"] = renderer.statistics.draws.toString()
    }
}
