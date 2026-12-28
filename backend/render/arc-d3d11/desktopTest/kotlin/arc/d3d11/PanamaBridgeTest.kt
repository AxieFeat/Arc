package arc.d3d11

import arc.d3d.D3dDriver
import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.HexFormat
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class PanamaBridgeTest {

    @Test
    fun selectsExplicitProfile() {
        assertSame(Native, selectD3d11Bridge(false))
        assertSame(PanamaBridge, selectD3d11Bridge(true))
    }

    @Test
    fun usesSliceCapacityAndCursor() {
        val storage = ByteBuffer.allocateDirect(SOURCE_BYTES)
        repeat(storage.capacity()) { index -> storage.put(index, index.toByte()) }
        val slice = storage.slice(SLICE_START, SLICE_BYTES)
        slice.position(1)
        slice.limit(4)

        val segment = directUploadSegment(slice)
        assertTrue(segment.isNative)
        assertEquals(SLICE_BYTES.toLong(), segment.byteSize())
        assertContentEquals(ByteArray(SLICE_BYTES) { (SLICE_START + it).toByte() }, segment.toArray(JAVA_BYTE))
        assertEquals(1, slice.position())
        assertEquals(4, slice.limit())
        assertFailsWith<IllegalStateException> { directUploadSegment(ByteBuffer.allocate(4)) }
        assertFailsWith<IllegalStateException> { directUploadSegment(ByteBuffer.allocateDirect(0)) }
    }

    @Test
    fun validatesReadBeforeAccess() {
        val destination = byteArrayOf(1, 2, 3, 4)
        PanamaBridge.readInto(INVALID_BUFFER, 0, destination, destination.size, 0)
        assertFailsWith<IllegalStateException> { PanamaBridge.readInto(INVALID_BUFFER, -1, destination, 0, 0) }
        assertFailsWith<IllegalStateException> { PanamaBridge.readInto(INVALID_BUFFER, 0, destination, Int.MAX_VALUE, 2) }
        assertContentEquals(byteArrayOf(1, 2, 3, 4), destination)
    }

    @Test
    fun clearPairPreservesRawWords() {
        val first = Float.fromBits(LOW_COLOR_WORD)
        val second = Float.fromBits(HIGH_COLOR_WORD)
        val pair = PanamaFloatPair.of(first, second)
        assertEquals(first.toRawBits(), pair.first.toRawBits())
        assertEquals(second.toRawBits(), pair.second.toRawBits())
        val reversed = PanamaFloatPair.of(second, first)
        assertEquals(second.toRawBits(), reversed.first.toRawBits())
        assertEquals(first.toRawBits(), reversed.second.toRawBits())
    }

    @Test
    fun rejectsVirtualThreads() {
        val failure = AtomicReference<Throwable?>()
        Thread.ofVirtual().start {
            failure.set(runCatching { PanamaBridge.close() }.exceptionOrNull())
        }.join()
        val rejected = assertIs<IllegalStateException>(failure.get())
        assertTrue("platform render thread" in rejected.message.orEmpty())
    }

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

    @Test
    fun actualInvalidWindowNoGpu() {
        requireWindowsX64()
        D3dDriver(D3D11, PanamaBridge).loadLibrary()
        repeat(2) {
            val invalidWindow = assertFailsWith<IllegalStateException> { PanamaBridge.open(0L, false) }
            assertTrue("HWND failed, HRESULT 0x80070006" in invalidWindow.message.orEmpty())
            val noDevice = assertFailsWith<IllegalStateException> { PanamaBridge.downlevel() }
            assertTrue(NO_DEVICE in noDevice.message.orEmpty())
            val noClear = assertFailsWith<IllegalStateException> { PanamaBridge.clear(INVALID_BUFFER, 0, 0f, 0f, 0f, 1f) }
            assertTrue(NO_DEVICE in noClear.message.orEmpty())
            assertFailsWith<IllegalStateException> { PanamaBridge.ready(INVALID_BUFFER) }

            val destination = ByteArray(3) { (READ_SENTINEL_START + it).toByte() }
            val expected = destination.copyOf()
            assertFailsWith<IllegalStateException> { PanamaBridge.readInto(INVALID_BUFFER, 0, destination, 1, 1) }
            assertContentEquals(expected, destination)
            PanamaBridge.close()
        }
    }

    @Test
    fun actualStatusAndBooleanOutput() {
        requireWindowsX64()
        D3dDriver(D3D11, Native).loadLibrary()
        val bindings = PanamaBindings(SymbolLookup.loaderLookup())
        Arena.ofConfined().use { arena ->
            val output = arena.allocate(JAVA_INT)
            val capacity = DIAGNOSTIC_CAPACITY
            val diagnostic = arena.allocate(capacity.toLong())
            output.set(JAVA_INT, 0, UNWRITTEN_RESULT)
            assertEquals(1, bindings.device.downlevel(output))
            assertEquals(UNWRITTEN_RESULT, output.get(JAVA_INT, 0))
            assertEquals(0, bindings.device.lastError(diagnostic, capacity))
            assertTrue(NO_DEVICE in diagnostic.getString(0))
            assertEquals(0, bindings.device.close())
            assertEquals(0, bindings.device.lastError(diagnostic, capacity))
            assertEquals("", diagnostic.getString(0))
        }
        reportBridgeResource()
    }

    private fun reportBridgeResource() {
        // D3dDriver and D3dLibraries share the loader which extracts this absolute resource.
        val input = checkNotNull(D3dDriver::class.java.getResourceAsStream("/windows-x64/arc-d3d11.dll"))
        val hash = input.use { HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(it.readBytes())) }
        println("D3D11_PANAMA_LOADED_RESOURCE_SHA256=$hash")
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
        const val SOURCE_BYTES = 12
        const val SLICE_START = 3
        const val SLICE_BYTES = 5
        const val INVALID_BUFFER = 123
        const val READ_SENTINEL_START = 7
        const val DIAGNOSTIC_CAPACITY = 1024
        const val UNWRITTEN_RESULT = 77
        const val LOW_COLOR_WORD = Int.MIN_VALUE
        const val HIGH_COLOR_WORD = 0x7FC0_1357
    }
}

private fun dispatchExport(lookup: SymbolLookup) = Linker.nativeLinker().downcallHandle(
    lookup.find("arc_d3d11_dispatch_v1").orElseThrow(),
    FunctionDescriptor.of(JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, JAVA_INT),
)
