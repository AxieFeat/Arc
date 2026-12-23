package arc.samples

import arc.graphics.DrawerMode
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.renderer.GreedySlice
import arc.renderer.VertexArena
import korlibs.math.geom.Matrix4

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class SectionSample(private val origin: Int) {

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
        for (z in 0..15) {
            for (u in 0..15) {
                val x = origin + u
                if (!isSolid(x, z, loaded, removed)) continue
                faces++
                if (!isSolid(x + 1, z, loaded, removed)) faces++
                if (!isSolid(x - 1, z, loaded, removed)) faces++
                if (!isSolid(x, z + 1, loaded, removed)) faces++
                if (!isSolid(x, z - 1, loaded, removed)) faces++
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
