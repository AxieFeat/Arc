package arc.graphics

import java.nio.ByteBuffer

/**
 * Transfers on GL and ES without disturbing raw host copy-target bindings. Devices with
 * native named-buffer support do not query or bind either copy target.
 */
class ImmediateTransfers(
    private val commands: TransferCommands,
    private val readTarget: Int,
    private val writeTarget: Int,
    private val named: NamedTransferCommands?
) {

    constructor(commands: TransferCommands, readTarget: Int, writeTarget: Int) :
        this(commands, readTarget, writeTarget, null)

    fun allocate(id: Int, size: Long, memory: MemoryUsage) {
        if (named != null) named.reserve(id, size, memory)
        else bound(writeTarget, id) { commands.reserve(size, memory) }
    }

    fun write(id: Int, offset: Long, data: ByteBuffer, orphan: Boolean) {
        if (named != null) named.update(id, offset, data, orphan)
        else bound(writeTarget, id) { commands.update(offset, data, orphan) }
    }

    fun copy(source: Int, target: Int, from: Long, to: Long, bytes: Long) {
        if (named != null) {
            named.transfer(source, target, from, to, bytes)
        } else {
            bound(readTarget, source) {
                bound(writeTarget, target) { commands.transfer(from, to, bytes) }
            }
        }
    }

    fun read(id: Int, offset: Int, bytes: Int): ByteArray {
        val result = ByteArray(bytes)
        if (named != null) {
            copyMapped(result, named.map(id, offset.toLong(), bytes.toLong())) { named.unmap(id) }
        } else {
            bound(readTarget, id) {
                copyMapped(result, commands.map(offset.toLong(), bytes.toLong())) { commands.unmap() }
            }
        }
        return result
    }

    private inline fun copyMapped(result: ByteArray, mapped: ByteBuffer?, unmap: () -> Boolean) {
        val data = checkNotNull(mapped) { "Could not map readback buffer" }
        try {
            data.get(result)
        } finally {
            check(unmap()) { "Invalid readback contents" }
        }
    }

    private inline fun bound(target: Int, id: Int, block: () -> Unit) {
        val previous = commands.binding(target)
        if (previous == id) {
            block()
            return
        }
        commands.bind(target, id)
        try {
            block()
        } finally {
            commands.bind(target, previous)
        }
    }
}
