package arc.samples

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.GeometryDraw
import arc.graphics.GraphicsDevice
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.Mesh
import arc.graphics.vertex.MeshSection
import arc.graphics.vertex.VertexBufferView
import arc.graphics.vertex.VertexFormat
import arc.graphics.vertex.VertexFormatElement
import java.lang.management.ManagementFactory
import java.lang.management.ThreadMXBean

private const val VALIDATIONS_PER_ROUND = 1_000_000

internal fun measureGeometryValidation() {
    val clock = ManagementFactory.getThreadMXBean()
    check(clock.isCurrentThreadCpuTimeSupported) { "Thread CPU timing is unavailable" }
    clock.isThreadCpuTimeEnabled = true
    ValidationCommands.run(clock)
}

private object ValidationCommands : GeometryFixture() {

    fun run(clock: ThreadMXBean) {
        val vertex = VertexFormat.builder().add(VertexFormatElement.POSITION).add(VertexFormatElement.UV).add(VertexFormatElement.COLOR).build()
        val position = VertexFormat.builder().add(VertexFormatElement.POSITION).build()
        val section = MeshSection(0, 3)
        val bytes = section.count * vertex.nextOffset
        device.createBuffer(BufferDescription(bytes.toLong(), setOf(BufferUsage.VERTEX))).use { storage ->
            packed(bytes) { storage.write(it) }
            val single = Mesh(VertexBufferView(BufferRange(storage), position, vertices = section.count))
            val meshes = Array(2) { Mesh(VertexBufferView(BufferRange(storage), vertex, vertices = section.count)) }
            InstanceBuffer.create(InstanceFormat.TRANSFORM_COLOR, 1, device = device).use { instances ->
                instances.update { add(ByteArray(instances.format.nextOffset)) }
                val ordinary = Array(2) { GeometryDraw(single, section, null, 1, 0) }
                val instanced = Array(2) { GeometryDraw(meshes[it], section, instances, 1, 0) }
                repeat(8) { round ->
                    measureValidation(round, "ordinary", ordinary, device, clock)
                    measureValidation(round, "instanced", instanced, device, clock)
                }
            }
        }
    }
}

private fun measureValidation(round: Int, label: String, commands: Array<GeometryDraw>, device: GraphicsDevice, clock: ThreadMXBean) {
    val started = clock.currentThreadCpuTime
    repeat(VALIDATIONS_PER_ROUND) { index -> commands[index and 1].validate(device) }
    val elapsed = clock.currentThreadCpuTime - started
    println("round=$round validation=$label cpu-ns-per-command=${elapsed.toDouble() / VALIDATIONS_PER_ROUND}")
}
