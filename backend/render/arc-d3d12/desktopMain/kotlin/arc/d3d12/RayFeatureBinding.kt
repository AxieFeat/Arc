package arc.d3d12

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandle

internal class RayFeatureBinding(lookup: SymbolLookup) {

    private val query = bind(lookup)

    fun features(): Int {
        Arena.ofConfined().use { arena ->
            val output = arena.allocate(ValueLayout.JAVA_INT)
            val error = arena.allocate(ERROR_CAPACITY.toLong())
            // Every byte starts outside the valid v1 word so an incomplete write cannot advertise a feature.
            output.set(ValueLayout.JAVA_INT, 0L, UNWRITTEN)
            error.set(ValueLayout.JAVA_BYTE, 0L, 0)

            val status = query.invokeExact(output, error, ERROR_CAPACITY) as Int
            check(status == 0) { failureMessage(error, status) }

            val features = output.get(ValueLayout.JAVA_INT, 0L)
            check(features != UNWRITTEN) { "D3D12 Panama ray feature query did not write its result" }
            check((features and V1_FEATURE_MASK) == features) { "Invalid D3D12 Panama ray feature mask" }
            return features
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

        return message.ifBlank { "D3D12 Panama ray feature query failed (status $status)" }
    }

    companion object {

        const val SYMBOL = "arc_d3d12_ray_features_v1"
        const val ERROR_CAPACITY = 256

        private const val UNWRITTEN = -1
        private const val V1_FEATURE_MASK = 3 // Query and pipeline, as defined by the v1 native export.

        val DESCRIPTOR = FunctionDescriptor.of(
            ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT
        )
    }
}
