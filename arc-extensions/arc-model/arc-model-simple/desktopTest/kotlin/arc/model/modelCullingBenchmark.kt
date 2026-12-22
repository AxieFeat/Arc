package arc.model

import arc.ArcObjectProvider
import arc.model.cube.Cube
import arc.model.cube.CubeFace
import arc.model.cube.SimpleCube
import arc.model.cube.SimpleCubeFace
import arc.model.texture.SimpleModelTexture
import korlibs.math.geom.Vector3F
import java.lang.management.ManagementFactory

private val clock = ManagementFactory.getThreadMXBean()
private val skin = SimpleCubeFace()

/** Compare complete startup culls on three deterministic layouts. Model construction and checksums are outside the timed interval. */
fun main() {
    check(clock.isCurrentThreadCpuTimeSupported)
    clock.isThreadCpuTimeEnabled = true
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    SimpleModelFactories.bootstrap(ArcObjectProvider)
    for ((name, cubes) in listOf("dense" to dense(), "sparse" to sparse(), "large-over-tile" to tiled())) {
        repeat(ROUNDS) { round ->
            val first = measure(cubes, round % 2 == 0)
            val second = measure(cubes, round % 2 != 0)
            check(first.masks.contentEquals(second.masks)) { "Culling differs on $name" }
            val scalar = if (round % 2 == 0) second else first
            val indexed = if (round % 2 == 0) first else second
            val timing = "scalar-cpu-ns=${scalar.nanos} indexed-cpu-ns=${indexed.nanos}"
            println("round=$round shape=$name cubes=${cubes.size} $timing checksum=${first.masks.contentHashCode()}")
        }
    }
}

private data class Measurement(val masks: IntArray, val nanos: Long)

private fun measure(source: List<Cube>, indexed: Boolean): Measurement {
    val model = SimpleModel(source.map { it.copy() }, texture = SimpleModelTexture())
    val start = clock.currentThreadCpuTime
    if (indexed) {
        model.cullFaces()
    } else {
        for (cube in model.cubes) {
            cube.removeFaceIf { (face, settings) -> settings.isCullable && model.hasNearFace(cube, face) }
        }
    }
    val nanos = clock.currentThreadCpuTime - start
    val masks = IntArray(model.cubes.size) { index -> model.cubes[index].faces.keys.fold(0) { bits, face -> bits or (1 shl face.ordinal) } }
    return Measurement(masks, nanos)
}

private fun dense() = buildList {
    for (x in 0 until DENSE_SIDE) {
        for (y in 0 until DENSE_SIDE) {
            for (z in 0 until DENSE_SIDE) {
                val start = Vector3F(x.toFloat(), y.toFloat(), z.toFloat())
                add(box(start, start + Vector3F.ONE))
            }
        }
    }
}

private fun sparse() = List(SPARSE_COUNT) { index ->
    val start = Vector3F(index * 2.5f, (index % 7) * 0.125f, index % 17 * 0.375f)
    box(start, start + SPARSE_EXTENT)
}

private fun tiled() = buildList {
    add(box(Vector3F(-TILE_WIDTH, 0f, 0f), Vector3F(0f, TILE_SIDE * TILE_WIDTH, TILE_SIDE * TILE_HEIGHT)))
    for (y in 0 until TILE_SIDE) {
        for (z in 0 until TILE_SIDE) {
            val start = Vector3F(0f, y * TILE_WIDTH, z * TILE_HEIGHT)
            add(box(start, start + Vector3F(1f, TILE_WIDTH, TILE_HEIGHT)))
        }
    }
}

private fun box(from: Vector3F, to: Vector3F) = SimpleCube(
    from = from, to = to, faces = Face.entries.associateWithTo(mutableMapOf<Face, CubeFace>()) { skin }
)

private const val DENSE_SIDE = 12
private val SPARSE_EXTENT = Vector3F(0.625f, 0.375f, 0.125f)
private const val SPARSE_COUNT = 1536
private const val TILE_SIDE = 24
private const val TILE_WIDTH = 0.25f
private const val TILE_HEIGHT = 0.5f
private const val ROUNDS = 6
