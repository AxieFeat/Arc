package arc.d3d12

import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.util.Optional

/** Scoped FFM fixture shared by binding contracts and invalid v1 mask tests. */
internal object RayFeatureBindingFixture {

    private const val SUCCESS = 0

    fun withBinding(owner: Class<*>, name: String, verify: (RayFeatureBinding) -> Unit) {
        Arena.ofConfined().use { arena ->
            val method = MethodHandles.lookup().findStatic(
                owner,
                name,
                MethodType.methodType(Integer.TYPE, MemorySegment::class.java, MemorySegment::class.java, Integer.TYPE)
            )
            val address = Linker.nativeLinker().upcallStub(method, RayFeatureBinding.DESCRIPTOR, arena)
            verify(RayFeatureBinding(lookup(address)))
        }
    }

    fun lookup(address: MemorySegment?): SymbolLookup = SymbolLookup { name ->
        if (name == RayFeatureBinding.SYMBOL) Optional.ofNullable(address) else Optional.empty()
    }

    fun success(output: MemorySegment, error: MemorySegment, capacity: Int, features: Int): Int {
        output.reinterpret(ValueLayout.JAVA_INT.byteSize()).set(ValueLayout.JAVA_INT, 0L, features)
        error.reinterpret(capacity.toLong()).set(ValueLayout.JAVA_BYTE, 0L, 0)
        return SUCCESS
    }
}
