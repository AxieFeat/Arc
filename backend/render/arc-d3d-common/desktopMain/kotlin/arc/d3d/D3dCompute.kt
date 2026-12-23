package arc.d3d

import arc.graphics.ComputeBinding
import arc.graphics.ComputePipeline
import arc.graphics.ComputeResource
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer

/**
 * Each storage range maps to a raw UAV at the same register index.
 */
@Suppress("MagicNumber") // Numeric slots match the Direct3D bridge and shader layout.
internal class D3dCompute(
    private val context: D3dContext,
    source: String,
    private val bindings: List<ComputeBinding>,
    private val words: Int
) : ComputePipeline {

    override val resourceGeneration = context.resourceGeneration
    private val id = context.allocate()
    private val groups = IntArray(3)
    private val slots = IntArray(bindings.size * 3)
    private var closed = false

    init {
        require(words in 0..48 && bindings.size in 1..context.capabilities.maxStorageBuffers)
        require(bindings.none { it.image || it.sampled }) { "Expected raw storage buffers" }
        val code = if (source.startsWith("/")) {
            val suffix = if (context.driver == "d3d11") "hlsl" else "cs.dxil"
            checkNotNull(javaClass.getResourceAsStream("$source.$suffix")) { "Missing kernel $source.$suffix" }.use { it.readBytes() }
        } else {
            require(context.driver == "d3d11") { "Use a compiled DXIL resource path" }
            source.encodeToByteArray()
        }
        context.bridge.kernel(id, code)
    }

    override fun dispatch(resources: List<ComputeResource>, groupsX: Int, groupsY: Int, groupsZ: Int, constants: IntArray) {
        context.checkFrame()
        check(!closed)
        require(resources.size == bindings.size && constants.size == words)
        require(groupsX in 0..65535 && groupsY in 0..65535 && groupsZ in 0..65535)
        if (groupsX == 0 || groupsY == 0 || groupsZ == 0) return

        for (i in resources.indices) {
            val range = (resources[i] as StorageBuffer).range
            val buffer = range.buffer as D3dBuffer
            require(buffer.device === context.device && range.offset % 4 == 0L && range.size % 4 == 0L)
            require((0 until i).none { slots[it * 3] == buffer.id }) { "A buffer cannot occupy two UAV registers" }
            val bytes = if (bindings[i].access == StorageAccess.WRITE) 0L else range.size
            buffer.requireInitialized(range.offset, bytes)
            slots[i * 3] = buffer.id
            slots[i * 3 + 1] = range.offset.toInt() / 4
            slots[i * 3 + 2] = range.size.toInt() / 4
        }
        // The thread-owned JNI bridge consumes both packets synchronously, including the group counts.
        groups[0] = groupsX
        groups[1] = groupsY
        groups[2] = groupsZ
        context.bridge.dispatch(id, groups, slots, constants)
        for (i in bindings.indices) {
            if (bindings[i].access != StorageAccess.WRITE) continue
            val range = (resources[i] as StorageBuffer).range
            (range.buffer as D3dBuffer).publish(range.offset, range.size)
        }
    }

    override fun cleanup() {
        if (closed) return
        context.release(id)
        closed = true
    }
}
