package arc.graphics

import arc.ArcObjectProvider
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import java.lang.management.ManagementFactory

private const val VERTICES = 8_192
private const val BATCHES = 100
private const val ROUNDS = 5

/**
 * Measures packing reusable CPU storage, not uploading or drawing. Pass `common` or `native` and
 * run each implementation in a separate JVM so its writer has an independent warm-up.
 * The record is position float3, UV float2, RGBA8, normal byte3 and one byte of padding.
 */
fun main(args: Array<String>) {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()
    val factory = when (args.single()) {
        "common" -> PackedDrawBuffer.Factory
        "native" -> NativeDrawBuffer.Factory
        else -> error("Expected common or native")
    }
    val format = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.COLOR)
        .add(VertexFormatElement.NORMAL)
        .add(VertexFormatElement.PADDING)
        .build()
    val timer = ManagementFactory.getThreadMXBean()
    check(timer.isCurrentThreadCpuTimeSupported) { "Thread CPU timing is unavailable" }
    timer.isThreadCpuTimeEnabled = true
    val bytes = VERTICES * format.nextOffset
    factory.create(DrawerMode.TRIANGLES, format, bytes / Float.SIZE_BYTES).use { writer ->
        repeat(ROUNDS) { round ->
            val before = timer.currentThreadCpuTime
            repeat(BATCHES) { batch ->
                writer.clear()
                repeat(VERTICES) { index ->
                    val x = index.toFloat()
                    writer.addVertex(x, batch.toFloat(), -x)
                        .setTexture(0f, 1f)
                        .setColor(index, batch, 0, alpha = 0xff)
                        .setNormal(0f, 1f, 0f)
                }
                val packed = writer.finish()
                check(packed.remaining() == bytes && packed.getFloat(bytes - format.nextOffset) == (VERTICES - 1).toFloat())
            }
            val elapsed = timer.currentThreadCpuTime - before
            println("round=$round mode=${args.single()} cpu-ns-per-vertex=${elapsed.toDouble() / (VERTICES * BATCHES)}")
        }
    }
}
