package arc.d3d11

import arc.d3d.D3dDriver
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_INT
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class PanamaDispatchTest {

    @Test
    fun validatesDispatchBeforeAccess() {
        val groups = intArrayOf(1, 2, MAX_GROUPS)
        val slots = intArrayOf(1, 0, 1)
        val empty = IntArray(0)
        fun reject(counts: IntArray, resources: IntArray, values: IntArray, expected: String) {
            val failure = assertFailsWith<IllegalStateException> { PanamaBridge.dispatch(1, counts, resources, values) }
            assertEquals(expected, failure.message)
        }

        reject(intArrayOf(1, 1), slots, empty, INVALID_GROUPS)
        reject(intArrayOf(1, 1, 1, 1), slots, empty, INVALID_GROUPS)
        reject(intArrayOf(0, 1, 1), slots, empty, INVALID_GROUPS)
        reject(intArrayOf(1, -1, 1), slots, empty, INVALID_GROUPS)
        reject(intArrayOf(1, 1, MAX_GROUPS + 1), slots, empty, INVALID_GROUPS)
        reject(groups, empty, empty, INVALID_BINDINGS)
        reject(groups, IntArray(4), empty, INVALID_BINDINGS)
        reject(groups, IntArray(MAX_SLOT_WORDS + 3), empty, INVALID_BINDINGS)
        reject(groups, slots, IntArray(MAX_CONSTANT_WORDS + 1), INVALID_CONSTANTS)
        val failure = AtomicReference<Throwable?>()
        Thread.ofVirtual().start {
            failure.set(runCatching { PanamaBridge.dispatch(1, groups, slots, empty) }.exceptionOrNull())
        }.join()
        assertTrue("platform render thread" in assertIs<IllegalStateException>(failure.get()).message.orEmpty())
    }

    @Test
    fun actualDispatchNoGpu() {
        requireWindowsX64()
        D3dDriver(D3D11, PanamaBridge).loadLibrary()
        val lookup = SymbolLookup.loaderLookup()
        val device = PanamaBindings(lookup).device
        Arena.ofConfined().use { arena ->
            val diagnostic = arena.allocate(DIAGNOSTIC_CAPACITY.toLong())
            val slot = arena.allocate(JAVA_INT, 3)
            val handle = dispatchExport(lookup)
            fun reject(slots: MemorySegment, length: Int, values: MemorySegment, count: Int, expected: String) {
                val status = handle.invokeExact(1, 1, 2, 3, slots, length, values, count) as Int
                assertEquals(1, status)
                assertEquals(0, device.lastError(diagnostic, DIAGNOSTIC_CAPACITY))
                assertEquals(expected, diagnostic.getString(0))
            }

            val empty = MemorySegment.NULL
            val invalidAxis = handle.invokeExact(1, 1, 2, 0, slot, 3, empty, 0) as Int
            assertEquals(1, invalidAxis)
            assertEquals(0, device.lastError(diagnostic, DIAGNOSTIC_CAPACITY))
            assertEquals(INVALID_GROUPS, diagnostic.getString(0))
            reject(empty, 3, empty, 0, INVALID_BINDINGS)
            reject(slot, -1, empty, 0, INVALID_BINDINGS)
            reject(slot, 2, empty, 0, INVALID_BINDINGS)
            reject(slot, Int.MAX_VALUE, empty, 0, INVALID_BINDINGS)
            reject(slot, 3, empty, 1, INVALID_CONSTANTS)
            reject(slot, 3, slot, -1, INVALID_CONSTANTS)
            reject(slot, 3, slot, Int.MAX_VALUE, INVALID_CONSTANTS)
            val groups = intArrayOf(1, 2, MAX_GROUPS)
            val slots = IntArray(MAX_SLOT_WORDS) { index -> if (index % 3 == 0) index + 1 else 1 }
            for (values in listOf(IntArray(0), IntArray(MAX_CONSTANT_WORDS) { HIGH_COLOR_WORD })) {
                val failure = assertFailsWith<IllegalStateException> { PanamaBridge.dispatch(1, groups, slots, values) }
                assertTrue(NO_DEVICE in failure.message.orEmpty())
            }
            PanamaBridge.close()
            assertEquals(0, device.lastError(diagnostic, DIAGNOSTIC_CAPACITY))
            assertEquals("", diagnostic.getString(0))
        }
    }

    private fun requireWindowsX64() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") in setOf("amd64", "x86_64"))
    }

    private companion object {

        const val MAX_GROUPS = 65535
        const val MAX_SLOT_WORDS = 24
        const val MAX_CONSTANT_WORDS = 48
        const val INVALID_GROUPS = "Invalid dispatch groups"
        const val INVALID_BINDINGS = "Invalid dispatch bindings"
        const val INVALID_CONSTANTS = "Invalid dispatch constants"
        const val D3D11 = "d3d11"
        const val NO_DEVICE = "No active Direct3D device"
        const val DIAGNOSTIC_CAPACITY = 1024
        const val HIGH_COLOR_WORD = 0x7FC0_1357
    }
}

private fun dispatchExport(lookup: SymbolLookup) = Linker.nativeLinker().downcallHandle(
    lookup.find("arc_d3d11_dispatch_v1").orElseThrow(),
    FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT),
)
