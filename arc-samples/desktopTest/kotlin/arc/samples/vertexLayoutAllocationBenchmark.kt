package arc.samples

import arc.ArcObjectProvider
import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryDraw
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBufferView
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
    val vertexLocations = (0 until 3).toList()
    val instanceLocations = (3 until 8).toList()
    check(expected.streams.map { stream -> stream.attributes.map { it.location } } == listOf(vertexLocations, instanceLocations))

    repeat(4) { round ->
        val before = allocations.getThreadAllocatedBytes(thread)
        repeat(APPENDS_PER_ROUND) {
            lastLayout = base.withInstances(instance)
        }
        val bytes = allocations.getThreadAllocatedBytes(thread) - before
        println("round=$round bytes-per-append=${bytes.toDouble() / APPENDS_PER_ROUND}")
    }
    check(lastLayout == expected)
    PreparedCommands.measure(allocations, thread, mesh, instance.format)
    measureLayoutLookups()
    measureGeometryValidation()
}

private object PreparedCommands : GeometryFixture() {

    @Volatile
    private var lastDraw: GeometryDraw? = null

    fun measure(allocations: ThreadMXBean, thread: Long, vertexFormat: VertexFormat, instanceFormat: VertexFormat) {
        val section = MeshSection(0, 3)
        val bytes = section.count * vertexFormat.nextOffset
        device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX))).use { storage ->
            val meshes = Array(2) { Mesh(VertexBufferView(BufferRange(storage), vertexFormat, vertices = section.count)) }
            InstanceBuffer.create(instanceFormat, 1, device = device).use { instances ->
                repeat(4) { round ->
                    val before = allocations.getThreadAllocatedBytes(thread)
                    repeat(APPENDS_PER_ROUND) { index ->
                        lastDraw = GeometryDraw(meshes[index and 1], section, instances, 1, 0)
                    }
                    val allocated = allocations.getThreadAllocatedBytes(thread) - before
                    println("round=$round bytes-per-prepared-command=${allocated.toDouble() / APPENDS_PER_ROUND}")
                }
                check(lastDraw?.layout?.streams?.size == 2)
            }
        }
        lastDraw = null
    }
}
