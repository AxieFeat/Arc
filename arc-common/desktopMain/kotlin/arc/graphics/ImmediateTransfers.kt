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

    fun read(id: Int, offset: Int, bytes: Int): ByteArray =
        ByteArray(bytes).also { readInto(id, offset, it, 0, bytes) }

    /** Copies exactly [bytes] mapped bytes into caller-owned storage without retaining a native view. */
    fun readInto(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, bytes: Int) {
        require(offset >= 0 && bytes >= 0 && destinationOffset >= 0 && destinationOffset <= destination.size - bytes) {
            "Invalid readback range"
        }
        if (bytes == 0) return
        if (named != null) {
            copyMapped(named.map(id, offset.toLong(), bytes.toLong()), destination, destinationOffset, bytes) { named.unmap(id) }
        } else {
            bound(readTarget, id) {
                copyMapped(commands.map(offset.toLong(), bytes.toLong()), destination, destinationOffset, bytes) { commands.unmap() }
            }
        }
    }

    private inline fun copyMapped(mapped: ByteBuffer?, destination: ByteArray, offset: Int, bytes: Int, unmap: () -> Boolean) {
        val data = checkNotNull(mapped) { "Could not map readback buffer" }
        try {
            data.get(destination, offset, bytes)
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
