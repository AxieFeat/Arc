package arc.d3d11

import arc.d3d.D3dDriver
import java.lang.foreign.Arena
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.nio.ByteBuffer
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
    fun selectsOnlyExplicitTransitionProfile() {
        assertSame(Native, selectD3d11Bridge(false))
        assertSame(PanamaBridge, selectD3d11Bridge(true))
    }

    @Test
    fun directUploadUsesExactSlicedCapacityWithoutChangingCallerCursor() {
        val storage = ByteBuffer.allocateDirect(12)
        repeat(storage.capacity()) { index -> storage.put(index, index.toByte()) }
        val slice = storage.slice(3, 5)
        slice.position(1)
        slice.limit(4)

        val segment = directUploadSegment(slice)
        assertTrue(segment.isNative)
        assertEquals(5L, segment.byteSize())
        assertContentEquals(byteArrayOf(3, 4, 5, 6, 7), segment.toArray(JAVA_BYTE))
        assertEquals(1, slice.position())
        assertEquals(4, slice.limit())
        assertFailsWith<IllegalStateException> { directUploadSegment(ByteBuffer.allocate(4)) }
        assertFailsWith<IllegalStateException> { directUploadSegment(ByteBuffer.allocateDirect(0)) }
    }

    @Test
    fun emptyReadIntoAndInvalidDestinationAreResolvedBeforeNativeAccess() {
        val destination = byteArrayOf(1, 2, 3, 4)
        PanamaBridge.readInto(123, 0, destination, destination.size, 0)
        assertFailsWith<IllegalStateException> { PanamaBridge.readInto(123, -1, destination, 0, 0) }
        assertFailsWith<IllegalStateException> { PanamaBridge.readInto(123, 0, destination, Int.MAX_VALUE, 2) }
        assertContentEquals(byteArrayOf(1, 2, 3, 4), destination)
    }

    @Test
    fun virtualThreadsAreRejectedBeforeNativeAccess() {
        val failure = AtomicReference<Throwable?>()
        Thread.ofVirtual().start {
            failure.set(runCatching { PanamaBridge.close() }.exceptionOrNull())
        }.join()
        val rejected = assertIs<IllegalStateException>(failure.get())
        assertTrue("platform render thread" in rejected.message.orEmpty())
    }

    @Test
    fun actualWindowsExportsRejectAnInvalidWindowWithoutGpu() {
        requireWindowsX64()
        D3dDriver("d3d11", PanamaBridge).loadLibrary()
        repeat(2) {
            val invalidWindow = assertFailsWith<IllegalStateException> { PanamaBridge.open(0L, false) }
            assertTrue("HWND failed, HRESULT 0x80070006" in invalidWindow.message.orEmpty())
            val noDevice = assertFailsWith<IllegalStateException> { PanamaBridge.downlevel() }
            assertTrue("No active Direct3D device" in noDevice.message.orEmpty())
            assertFailsWith<IllegalStateException> { PanamaBridge.ready(123) }

            val destination = byteArrayOf(7, 8, 9)
            assertFailsWith<IllegalStateException> { PanamaBridge.readInto(123, 0, destination, 1, 1) }
            assertContentEquals(byteArrayOf(7, 8, 9), destination)
            PanamaBridge.close()
        }
    }

    @Test
    fun actualWindowsStatusAndDiagnosticsAreSeparateFromBooleanOutput() {
        requireWindowsX64()
        D3dDriver("d3d11", Native).loadLibrary()
        val bindings = PanamaBindings(SymbolLookup.loaderLookup())
        Arena.ofConfined().use { arena ->
            val output = arena.allocate(JAVA_INT)
            val capacity = 1024
            val diagnostic = arena.allocate(capacity.toLong())
            output.set(JAVA_INT, 0, 77)
            assertEquals(1, bindings.downlevel(output))
            assertEquals(77, output.get(JAVA_INT, 0))
            assertEquals(0, bindings.lastError(diagnostic, capacity))
            assertTrue("No active Direct3D device" in diagnostic.getString(0))
            assertEquals(0, bindings.close())
            assertEquals(0, bindings.lastError(diagnostic, capacity))
            assertEquals("", diagnostic.getString(0))
        }
    }

    private fun requireWindowsX64() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") in setOf("amd64", "x86_64"))
    }
}
