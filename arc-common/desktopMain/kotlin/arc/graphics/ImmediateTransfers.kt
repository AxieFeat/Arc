package arc.graphics

import java.nio.ByteBuffer

/**
 * Both GL APIs use the same copy targets as binding queries. Preserve both bindings even when mapping fails.
 */
class ImmediateTransfers(
    private val commands: TransferCommands,
    private val readTarget: Int,
    private val writeTarget: Int
) {

    fun allocate(id: Int, size: Long, memory: MemoryUsage) = bound(writeTarget, id) { commands.reserve(size, memory) }

    fun write(id: Int, offset: Long, data: ByteBuffer, orphan: Boolean) = bound(writeTarget, id) {
        commands.update(offset, data, orphan)
    }

    fun copy(source: Int, target: Int, from: Long, to: Long, bytes: Long) = bound(readTarget, source) {
        bound(writeTarget, target) { commands.transfer(from, to, bytes) }
    }

    fun read(id: Int, offset: Int, bytes: Int): ByteArray {
        val result = ByteArray(bytes)
        bound(readTarget, id) {
            val data = checkNotNull(commands.map(offset.toLong(), bytes.toLong())) { "Could not map readback buffer" }
            try {
                data.get(result)
            } finally {
                check(commands.unmap()) { "Invalid readback contents" }
            }
        }
        return result
    }

    private inline fun bound(target: Int, id: Int, block: () -> Unit) {
        val previous = commands.binding(target)
        commands.bind(target, id)
        try {
            block()
        } finally {
            commands.bind(target, previous)
        }
    }
}
