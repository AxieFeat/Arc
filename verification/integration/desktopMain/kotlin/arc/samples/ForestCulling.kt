package arc.samples

import arc.d3d.Direct3DContext
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.IndexedCommands
import arc.graphics.MemoryUsage
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.graphics.vertex.InstanceBuffer
import arc.graphics.vertex.InstanceFormat
import arc.graphics.vertex.InstanceWriter
import arc.graphics.vertex.Mesh
import korlibs.math.geom.Vector2F

@Suppress("MagicNumber") // Keep the reference scene parameters next to the sample.
internal class ForestCulling(private val scene: GeometrySample, private val total: Int, fill: InstanceWriter.() -> Unit) {

    private val input = stream()
    private val visible = stream()
    private val arguments = scene.buffer(
        IndexedCommands.BYTES, MemoryUsage.DYNAMIC, BufferUsage.INDIRECT, BufferUsage.STORAGE, BufferUsage.TRANSFER_SOURCE
    )
    private val commands = IndexedCommands(BufferRange(arguments), 1)
    private val audit = scene.buffer(4, MemoryUsage.READBACK, BufferUsage.TRANSFER_DESTINATION)
    private val slots = listOf(StorageBuffer(input.range), StorageBuffer(visible.range), StorageBuffer(commands.arguments))
    private val pipeline = scene.own(scene.device.createComputePipeline(
        if (scene.context is Direct3DContext) "/direct/cull.cs" else CULL,
        listOf(ComputeBinding(StorageAccess.READ), ComputeBinding(StorageAccess.READ_WRITE), ComputeBinding(StorageAccess.READ_WRITE)), 3
    ))

    init {
        input.update(fill)
        // The atomic append only overwrites a prefix. Keep the entire published range initialized.
        visible.update(fill)
    }

    private fun stream(): InstanceBuffer {
        val storage = scene.buffer(total * FOREST_INSTANCE_BYTES, MemoryUsage.STATIC, BufferUsage.STORAGE, BufferUsage.VERTEX)
        return scene.own(InstanceBuffer.view(BufferRange(storage), InstanceFormat.TRANSFORM_COLOR, total))
    }

    fun compact(camera: Vector2F) {
        packed(IndexedCommands.BYTES) { data ->
            data[0] = TREE_INDICES.size
            data[4] = 0
            data[8] = 2
            data[12] = 0
            data[16] = 0
            arguments.write(data)
        }
        pipeline.dispatch(slots, (total + 63) / 64, constants = intArrayOf(camera.x.toBits(), camera.y.toBits(), total))
    }

    fun draw(mesh: Mesh) = scene.context.drawer.drawIndexedIndirect(mesh, commands, visible)

    fun copyCount() = arguments.copyTo(audit, 4, sourceOffset = 4)

    fun count() = audit.read().intAt(0)
}
