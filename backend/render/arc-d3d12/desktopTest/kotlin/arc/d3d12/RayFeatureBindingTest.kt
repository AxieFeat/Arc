package arc.d3d12

import arc.d3d12.RayFeatureBindingFixture.lookup
import arc.d3d12.RayFeatureBindingFixture.success
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RayFeatureBindingTest {

    @Test
    fun preservesZeroAndCapabilityBits() {
        withBinding(ZERO_STUB) { assertEquals(0, it.features()) }
        withBinding("queryOnly") { assertEquals(1, it.features()) }
        withBinding("pipelineOnly") { assertEquals(2, it.features()) }
        withBinding("supported") { assertEquals(SUPPORTED_FLAGS, it.features()) }
    }

    @Test
    fun rejectsFailureAndNoOutput() {
        withBinding("noOwner") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertEquals(NO_OWNER, failure.message)
        }
        withBinding("unterminated") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertTrue("status $FAILED" in failure.message.orEmpty())
        }
        withBinding("unwritten") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertTrue("did not write its result" in failure.message.orEmpty())
        }
    }

    @Test
    fun checksStatusBeforeMask() {
        withBinding("failedWithMask") {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertEquals(NO_OWNER, failure.message)
        }
    }

    @Test
    fun rejectsInvalidExports() {
        val missing = assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(null)) }
        assertTrue(RayFeatureBinding.SYMBOL in missing.message.orEmpty())
        assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(MemorySegment.NULL)) }
        assertFailsWith<IllegalStateException> { RayFeatureBinding(lookup(MemorySegment.ofArray(byteArrayOf(0)))) }
        withBinding(ZERO_STUB) { assertEquals(0, it.features()) }
    }

    private fun withBinding(name: String, verify: (RayFeatureBinding) -> Unit) {
        RayFeatureBindingFixture.withBinding(RayFeatureBindingTest::class.java, name, verify)
    }

    companion object {

        private const val ZERO_STUB = "zero"
        private const val NO_OWNER = "No active Direct3D device on this thread"
        private const val SUPPORTED_FLAGS = 3
        private const val SUCCESS = 0
        private const val INVALID_ARGUMENTS = 1
        private const val FAILED = 2

        @JvmStatic
        fun zero(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 0)

        @JvmStatic
        fun queryOnly(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 1)

        @JvmStatic
        fun pipelineOnly(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 2)

        @JvmStatic
        fun supported(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, SUPPORTED_FLAGS)

        @JvmStatic
        fun failedWithMask(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            if (output.address() == 0L || capacity <= 0) return INVALID_ARGUMENTS
            output.reinterpret(ValueLayout.JAVA_INT.byteSize()).set(ValueLayout.JAVA_INT, 0L, SUPPORTED_FLAGS)
            return noOwner(output, error, capacity)
        }

        @JvmStatic
        fun noOwner(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            if (output.address() == 0L || capacity <= 0) return INVALID_ARGUMENTS
            error.reinterpret(capacity.toLong()).setString(0L, NO_OWNER)
            return FAILED
        }

        @JvmStatic
        fun unterminated(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            if (output.address() == 0L || capacity <= 0) return INVALID_ARGUMENTS
            error.reinterpret(capacity.toLong()).fill('x'.code.toByte())
            return FAILED
        }

        @JvmStatic
        fun unwritten(output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            if (output.address() == 0L || capacity <= 0) return INVALID_ARGUMENTS
            error.reinterpret(capacity.toLong()).set(ValueLayout.JAVA_BYTE, 0L, 0)
            return SUCCESS
        }
    }
}
