package arc.samples

import arc.ArcObjectProvider
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.VertexBinding
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import arc.graphics.vertex.VertexInputRate
import arc.graphics.vertex.VertexLayout
import com.sun.management.ThreadMXBean
import java.lang.management.ManagementFactory

private const val APPENDS_PER_ROUND = 100_000

@Volatile
private var lastLayout: VertexLayout? = null

/**
 * Measures per-thread allocation for one representative immutable instance-layout append.
 * This measures CPU allocation only, not rendering speed or GPU memory.
 */
fun main() {
    ArcObjectProvider.install()
    ArcObjectProvider.bootstrap()

    val mesh = VertexFormat.builder()
        .add(VertexFormatElement.POSITION)
        .add(VertexFormatElement.UV)
        .add(VertexFormatElement.COLOR)
        .build()
    val base = VertexLayout(listOf(VertexBinding(mesh)))
    val instance = VertexBinding(InstanceFormat.TRANSFORM_COLOR, VertexInputRate.INSTANCE)
    val allocations = ManagementFactory.getPlatformMXBean(ThreadMXBean::class.java)
    check(allocations.isThreadAllocatedMemorySupported) { "Thread allocation accounting is unavailable" }
    allocations.isThreadAllocatedMemoryEnabled = true

    val thread = Thread.currentThread().threadId()
    val expected = base.withInstances(instance)
    check(expected.streams.map { stream -> stream.attributes.map { it.location } } == listOf(listOf(0, 1, 2), listOf(3, 4, 5, 6, 7)))

    repeat(4) { round ->
        val before = allocations.getThreadAllocatedBytes(thread)
        repeat(APPENDS_PER_ROUND) {
            lastLayout = base.withInstances(instance)
        }
        val bytes = allocations.getThreadAllocatedBytes(thread) - before
        println("round=$round bytes-per-append=${bytes.toDouble() / APPENDS_PER_ROUND}")
    }
    check(lastLayout == expected)
}
