package arc.d3d12

import arc.d3d12.RayFeatureBindingFixture.success
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class RayFeatureMaskTest {

    @Test
    fun rejectsLowByteOnly() {
        rejectsMask("lowByteOnly")
    }

    @Test
    fun rejectsHighByteOnly() {
        rejectsMask("highByteOnly")
    }

    @Test
    fun rejectsPositiveUnknownBits() {
        rejectsMask("unknownBit")
    }

    @Test
    fun rejectsNegativeUnknownBits() {
        rejectsMask("negativeMask")
    }

    private fun rejectsMask(name: String) {
        withBinding(name) {
            val failure = assertFailsWith<IllegalStateException> { it.features() }
            assertEquals(INVALID_MASK, failure.message)
        }
    }

    private fun withBinding(name: String, verify: (RayFeatureBinding) -> Unit) {
        RayFeatureBindingFixture.withBinding(RayFeatureMaskTest::class.java, name, verify)
    }

    companion object {

        private const val INVALID_MASK = "Invalid D3D12 Panama ray feature mask"
        private const val SUPPORTED_FLAGS = 3
        private const val SUCCESS = 0
        private const val INVALID_ARGUMENTS = 1

        // Both stores are incomplete, on either endian layout. The old sentinel admitted both as written masks.
        @JvmStatic
        fun lowByteOnly(output: MemorySegment, error: MemorySegment, capacity: Int): Int =
            partial(output, error, capacity, leastSignificant = true, value = 1)

        @JvmStatic
        fun highByteOnly(output: MemorySegment, error: MemorySegment, capacity: Int): Int =
            partial(output, error, capacity, leastSignificant = false, value = 0)

        @JvmStatic
        fun unknownBit(output: MemorySegment, error: MemorySegment, capacity: Int): Int = success(output, error, capacity, 4)

        @JvmStatic
        fun negativeMask(output: MemorySegment, error: MemorySegment, capacity: Int): Int =
            success(output, error, capacity, Int.MIN_VALUE or SUPPORTED_FLAGS)

        private fun partial(output: MemorySegment, error: MemorySegment, capacity: Int, leastSignificant: Boolean, value: Byte): Int {
            if (output.address() == 0L || capacity <= 0) return INVALID_ARGUMENTS
            val word = output.reinterpret(ValueLayout.JAVA_INT.byteSize())
            val last = word.byteSize() - 1L
            val lowOffset = if (ValueLayout.JAVA_INT.order() == ByteOrder.LITTLE_ENDIAN) 0L else last
            val offset = if (leastSignificant) lowOffset else last - lowOffset
            word.set(ValueLayout.JAVA_BYTE, offset, value)
            error.reinterpret(capacity.toLong()).set(ValueLayout.JAVA_BYTE, 0L, 0)
            return SUCCESS
        }
    }
}
