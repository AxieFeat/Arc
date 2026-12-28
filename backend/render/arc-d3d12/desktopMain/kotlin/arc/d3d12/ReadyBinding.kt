package arc.d3d12

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandle

internal class ReadyBinding(lookup: SymbolLookup) {

    private val query = bind(lookup)

    fun ready(id: Int): Boolean {
        Arena.ofConfined().use { arena ->
            val output = arena.allocate(JAVA_INT)
            val diagnostic = arena.allocate(ERROR_CAPACITY.toLong())
            output.set(JAVA_INT, 0L, -1)
            val status = query.invokeExact(id, output, diagnostic, ERROR_CAPACITY) as Int
            check(status == 0) { failureMessage(diagnostic, status) }
            return when (output.get(JAVA_INT, 0L)) {
                0 -> false
                1 -> true
                else -> error("Invalid or unwritten D3D12 readiness result")
            }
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

        return message.ifBlank { "D3D12 readiness query failed (status $status)" }
    }

    companion object {

        const val SYMBOL = "arc_d3d12_ready_v1"
        const val ERROR_CAPACITY = 256

        val DESCRIPTOR = FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS, JAVA_INT)
    }
}
