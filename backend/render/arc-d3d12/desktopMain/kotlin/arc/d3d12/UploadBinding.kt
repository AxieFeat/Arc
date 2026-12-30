package arc.d3d12

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle

internal class UploadBinding(lookup: SymbolLookup) {

    private val upload = bind(lookup)

    fun write(id: Int, offset: Int, data: MemorySegment) {
        val bytes = data.byteSize()
        check(data.isNative && bytes in 1L..Int.MAX_VALUE.toLong()) { INVALID_RANGE }
        check(offset >= 0 && offset <= Int.MAX_VALUE.toLong() - bytes) { INVALID_RANGE }
        Arena.ofConfined().use { arena ->
            val diagnostic = arena.allocate(ERROR_CAPACITY.toLong())
            val status = upload.invokeExact(id, offset, data, bytes.toInt(), diagnostic, ERROR_CAPACITY) as Int
            check(status in SUCCESS..FAILED) { "Unexpected D3D12 upload status $status" }
            check(status == SUCCESS) { failureMessage(diagnostic, status) }
        }
    }

    private fun bind(lookup: SymbolLookup): MethodHandle {
        val address = lookup.find(SYMBOL).orElseThrow { IllegalStateException("Missing D3D12 Panama export $SYMBOL") }
        check(address.isNative && address.address() != 0L) { "Invalid D3D12 Panama export $SYMBOL" }

        return Linker.nativeLinker().downcallHandle(address, DESCRIPTOR)
    }

    private fun failureMessage(error: MemorySegment, status: Int): String {
        val message = try {
            error.getString(0L)
        } catch (_: IndexOutOfBoundsException) {
            ""
        }

        return message.ifBlank { "D3D12 upload failed (status $status)" }
    }

    companion object {

        const val SYMBOL = "arc_d3d12_write_v1"
        const val ERROR_CAPACITY = 256
        private const val INVALID_RANGE = "Invalid D3D12 borrowed upload range"
        private const val SUCCESS = 0
        private const val FAILED = 2

        val DESCRIPTOR = FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT)
    }
}
