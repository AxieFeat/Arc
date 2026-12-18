package arc.samples

import arc.graphics.DrawerMode
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.renderer.ForwardRenderer
import arc.renderer.GreedySlice
import arc.renderer.Material
import arc.renderer.VertexArena
import arc.util.Color
import korlibs.math.geom.Matrix4
import kotlin.time.TimeSource

@Suppress("MagicNumber")
internal fun GeometrySample.chunkBoundary() {
    val renderer = own(ForwardRenderer(context, embedded, instancing))
    val arena = own(VertexArena(device))
    val soil = own(Material.unlit(tint = Color.of(127, 89, 49)))
    val grass = own(Material.unlit(tint = Color.of(36, 166, 51)))
    val blade = Mesh(treeVertices(TREE_INDICES))
    val west = SectionSample(0)
    val east = SectionSample(16)
    val sections = listOf(west, east)
    val start = TimeSource.Monotonic.markNow()

    fun capture(name: String, merge: Boolean, loaded: Boolean = true, removed: Boolean = false) = render(name) {
        renderer.render {
            for (section in sections) {
                if (!loaded && section === east) continue
                section.rebuild(this@chunkBoundary, arena, merge, loaded, removed)
                draw(Mesh(checkNotNull(section.lease).vertices), soil)
                for (matrix in section.vegetation) draw(blade, grass, matrix)
            }
        }
        report["$name-draws"] = renderer.statistics.draws.toString()
    }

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
        report["editWithCapture"] = before.elapsedNow().toString()
        report["topTriangles"] = "$referenceTriangles -> $triangles"
        report["pageBytes"] = arena.allocatedBytes.toString()
        report["total"] = start.elapsedNow().toString()
    } finally {
        sections.forEach { it.lease?.close() }
    }
}

@Suppress("MagicNumber")
private class SectionSample(private val origin: Int) {

    private val format = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
    private val mask = GreedySlice(16)
    var lease: VertexArena.Lease? = null
    var faces = 0
    var quads = 0
    val vegetation = mutableListOf<Matrix4>()

    private fun isSolid(x: Int, z: Int, loaded: Boolean, removed: Boolean): Boolean {
        return x in 0 until (if (loaded) 32 else 16) && z in 0..15 && !(removed && x == 15 && z == 8)
    }

    fun rebuild(sample: GeometrySample, arena: VertexArena, merge: Boolean, loaded: Boolean, removed: Boolean) {
        faces = 0
        quads = 0
        vegetation.clear()
        fun solid(x: Int, z: Int) = isSolid(x, z, loaded, removed)
        for (z in 0..15) {
            for (u in 0..15) {
                val x = origin + u
                if (!solid(x, z)) continue
                faces++
                if (!solid(x + 1, z)) faces++
                if (!solid(x - 1, z)) faces++
                if (!solid(x, z + 1)) faces++
                if (!solid(x, z - 1)) faces++
                mask[u, z] = if (merge) 1 else 1 + u + z * 16
                if ((x + z * 7) % 5 == 0) {
                    vegetation.add(Matrix4.IDENTITY.translated((x - 15.5f) / 16f, (z - 7.5f) / 8f, -0.5f).scaled(0.02f, 0.05f, 1f))
                }
            }
        }

        sample.context.drawer.begin(DrawerMode.TRIANGLES, format, 16 * 16 * 18).use { buffer ->
            mask.drain { u, v, width, height, _ ->
                val x = (origin + u - 16f) / 16f
                val y = (v - 8f) / 8f
                val right = x + width / 16f
                val top = y + height / 8f
                buffer.addVertex(x, y, 0f).addVertex(right, y, 0f).addVertex(right, top, 0f)
                buffer.addVertex(right, top, 0f).addVertex(x, top, 0f).addVertex(x, y, 0f)
                quads++
            }
            lease = arena.upload(buffer, lease)
        }
    }
}
