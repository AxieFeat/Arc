package arc.d3d12

import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.util.Optional
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RayFeatureBindingTest {

    @Test
    fun preservesZeroAndCapabilityBits() {
        withBinding("zero") { assertEquals(0, it.features()) }
        withBinding("supported") { assertEquals(3, it.features()) }
    }

    @Test
    fun preservesFailureAndRejectsAnUnwrittenResult() {
        withBinding("noOwner") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertEquals("No active Direct3D device on this thread", failure.message)
        }
        withBinding("unterminated") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertTrue("status 2" in failure.message.orEmpty())
        }
        withBinding("unwritten") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertTrue("did not write its result" in failure.message.orEmpty())
        }
    }

    @Test
    fun rejectsMissingAndInvalidExports() {
        val missing = assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(null)) }
        assertTrue(RayFeatureBinding.SYMBOL in missing.message.orEmpty())
        assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(MemorySegment.NULL)) }
        assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(MemorySegment.ofArray(byteArrayOf(0)))) }
        withBinding("zero") { assertEquals(0, it.features()) }
    }

    private fun withBinding(name: String, verify: (RayFeatureBinding) -> Unit) {
        Arena.ofConfined().use { arena ->
            val method = MethodHandles.lookup().findStatic(
                RayFeatureBindingTest::class.java,
                name,
                MethodType.methodType(Integer.TYPE, MemorySegment::class.java, MemorySegment::class.java, Integer.TYPE)
            )
            val address = Linker.nativeLinker().upcallStub(method, RayFeatureBinding.DESCRIPTOR, arena)
            verify(RayFeatureBinding(lookup(address)))
        }
    }

    private fun lookup(address: MemorySegment?): SymbolLookup = SymbolLookup { name ->
        if (name == RayFeatureBinding.SYMBOL) Optional.ofNullable(address) else Optional.empty()
    }

    @Suppress("UNUSED_PARAMETER", "UnusedParameter")
    companion object {

        @JvmStatic
        fun zero(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 0)

        @JvmStatic
        fun supported(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 3)

        @JvmStatic
        fun noOwner(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            error.reinterpret(capacity.toLong()).setString(0L, "No active Direct3D device on this thread")
            return 2
        }

        @JvmStatic
        fun unterminated(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            error.reinterpret(capacity.toLong()).fill('x'.code.toByte())
            return 2
        }

        @JvmStatic
        fun unwritten(output: MemorySegment, error: MemorySegment, capacity: Int): Int = 0

        private fun success(output: MemorySegment, error: MemorySegment, capacity: Int, features: Int): Int {
            output.reinterpret(ValueLayout.JAVA_INT.byteSize()).set(ValueLayout.JAVA_INT, 0L, features)
            error.reinterpret(capacity.toLong()).set(ValueLayout.JAVA_BYTE, 0L, 0)
            return 0
        }
    }
}
