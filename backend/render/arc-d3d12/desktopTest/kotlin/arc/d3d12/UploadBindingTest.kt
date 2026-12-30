package arc.d3d12

import arc.d3d.D3dDriver
import arc.d3d12.UploadBindingFixture.DESTINATION
import arc.d3d12.UploadBindingFixture.FAILED_BUFFER
import arc.d3d12.UploadBindingFixture.FAILED_MESSAGE
import arc.d3d12.UploadBindingFixture.FAILED_STATUS
import arc.d3d12.UploadBindingFixture.INVALID_ARGUMENTS
import arc.d3d12.UploadBindingFixture.INVALID_BUFFER
import arc.d3d12.UploadBindingFixture.INVALID_MESSAGE
import arc.d3d12.UploadBindingFixture.INVALID_STATUS
import arc.d3d12.UploadBindingFixture.MARKER
import arc.d3d12.UploadBindingFixture.NO_OWNER
import arc.d3d12.UploadBindingFixture.SLICE_BYTES
import arc.d3d12.UploadBindingFixture.SLICE_START
import arc.d3d12.UploadBindingFixture.SOURCE_BYTES
import arc.d3d12.UploadBindingFixture.UNKNOWN_BUFFER
import arc.d3d12.UploadBindingFixture.UNKNOWN_STATUS
import arc.d3d12.UploadBindingFixture.UNTERMINATED_BUFFER
import arc.d3d12.UploadBindingFixture.VALID_BUFFER
import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.nio.ByteBuffer
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class UploadBindingTest {

    @Test
    fun borrowsExactDirectCapacity() {
        val storage = ByteBuffer.allocateDirect(SOURCE_BYTES)
        repeat(SOURCE_BYTES) { storage.put(it, it.toByte()) }
        val prior = ByteArray(SOURCE_BYTES) { storage.get(it) }
        val slice = storage.slice(SLICE_START, SLICE_BYTES).asReadOnlyBuffer()
        slice.position(1)
        slice.limit(3)

        UploadBindingFixture.withBinding { binding ->
            val segment = uploadSegment(DESTINATION, slice)
            assertEquals(SLICE_BYTES.toLong(), segment.byteSize())
            binding.write(VALID_BUFFER, DESTINATION, segment)
        }

        assertEquals(1, slice.position())
        assertEquals(3, slice.limit())
        assertContentEquals(prior, ByteArray(SOURCE_BYTES) { storage.get(it) })
    }

    @Test
    fun rejectsBeforeNativeAccess() {
        val route = UploadBridge(Native)
        for (invalid in listOf(ByteBuffer.allocate(1), ByteBuffer.allocateDirect(0))) {
            val failure = assertFailsWith<IllegalStateException> { route.write(VALID_BUFFER, 0, invalid) }
            assertEquals("Expected direct buffer", failure.message)
        }
        val direct = ByteBuffer.allocateDirect(1)
        for (offset in listOf(-1, Int.MAX_VALUE)) {
            val failure = assertFailsWith<IllegalStateException> { route.write(VALID_BUFFER, offset, direct) }
            assertEquals("Invalid D3D12 upload range", failure.message)
        }

        UploadBindingFixture.withBinding { binding ->
            for (invalid in listOf(MemorySegment.ofArray(byteArrayOf(1)), MemorySegment.NULL)) {
                val failure = assertFailsWith<IllegalStateException> { binding.write(VALID_BUFFER, 0, invalid) }
                assertEquals("Invalid D3D12 borrowed upload range", failure.message)
            }
        }

        val task = FutureTask { runCatching { route.write(VALID_BUFFER, 0, direct) }.exceptionOrNull() }
        Thread.ofVirtual().start(task)
        val rejected = assertIs<IllegalStateException>(task.get(TIMEOUT_SECONDS, TimeUnit.SECONDS))
        assertTrue("platform render thread" in rejected.message.orEmpty())
    }

    @Test
    fun propagatesUploadStatus() {
        val storage = ByteBuffer.allocateDirect(1)
        val data = uploadSegment(0, storage)
        UploadBindingFixture.withBinding { binding ->
            assertEquals(INVALID_MESSAGE, assertFailsWith<IllegalStateException> { binding.write(INVALID_BUFFER, 0, data) }.message)
            assertEquals(FAILED_MESSAGE, assertFailsWith<IllegalStateException> { binding.write(FAILED_BUFFER, 0, data) }.message)
            val unterminated = assertFailsWith<IllegalStateException> { binding.write(UNTERMINATED_BUFFER, 0, data) }
            assertEquals("D3D12 upload failed (status $FAILED_STATUS)", unterminated.message)
            val unknown = assertFailsWith<IllegalStateException> { binding.write(UNKNOWN_BUFFER, 0, data) }
            assertEquals("Unexpected D3D12 upload status $UNKNOWN_STATUS", unknown.message)
        }
    }

    @Test
    fun rejectsInvalidUploadExports() {
        val missing = assertFailsWith<IllegalStateException> { UploadBinding(UploadBindingFixture.lookup(null)) }
        assertTrue(UploadBinding.SYMBOL in missing.message.orEmpty())
        assertFailsWith<IllegalStateException> { UploadBinding(UploadBindingFixture.lookup(MemorySegment.NULL)) }
        assertFailsWith<IllegalStateException> { UploadBinding(UploadBindingFixture.lookup(MemorySegment.ofArray(byteArrayOf(0)))) }
    }

    @Test
    fun actualUploadNoOwner() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") in setOf("amd64", "x86_64"))
        D3dDriver("d3d12", Native).loadLibrary()
        val storage = ByteBuffer.allocateDirect(1)
        storage.put(0, SENTINEL)
        val original = assertFailsWith<IllegalStateException> { Native.write(VALID_BUFFER, 0, storage) }
        val candidate = assertFailsWith<IllegalStateException> { UploadBridge(Native).write(VALID_BUFFER, 0, storage) }
        assertEquals(NO_OWNER, original.message)
        assertEquals(original.message, candidate.message)
        assertEquals(SENTINEL, storage.get(0))
        verifyActualAbi()
        println("$MARKER=${UploadBindingFixture.actualDigest()}")
    }

    private fun verifyActualAbi() {
        val address = SymbolLookup.loaderLookup().find(UploadBinding.SYMBOL).orElseThrow()
        val call = Linker.nativeLinker().downcallHandle(address, UploadBinding.DESCRIPTOR)
        Arena.ofConfined().use { arena ->
            val data = arena.allocate(1)
            val capacity = UploadBinding.ERROR_CAPACITY
            val diagnostic = arena.allocate(capacity.toLong() + 1)
            diagnostic.fill(SENTINEL)
            data.set(JAVA_BYTE, 0, SENTINEL)
            assertEquals(INVALID_STATUS, call.invokeExact(VALID_BUFFER, -1, data, 1, diagnostic, capacity) as Int)
            assertEquals(INVALID_ARGUMENTS, diagnostic.getString(0))
            assertEquals(INVALID_STATUS, call.invokeExact(VALID_BUFFER, 0, data, 0, diagnostic, capacity) as Int)
            assertEquals(INVALID_ARGUMENTS, diagnostic.getString(0))
            assertEquals(INVALID_STATUS, call.invokeExact(VALID_BUFFER, 0, data, 1, diagnostic, capacity + 1) as Int)
            assertEquals(INVALID_ARGUMENTS, diagnostic.getString(0))
            assertEquals(SENTINEL, diagnostic.get(JAVA_BYTE, capacity.toLong()))
            assertEquals(FAILED_STATUS, call.invokeExact(VALID_BUFFER, 0, data, 1, diagnostic, capacity) as Int)
            assertEquals(NO_OWNER, diagnostic.getString(0))
            assertEquals(SENTINEL, data.get(JAVA_BYTE, 0))

            val shared = arena.allocate(SHARED_BYTES.toLong())
            shared.fill(SENTINEL)
            val prior = shared.toArray(JAVA_BYTE)
            val overlap = shared.asSlice(1, 4)
            assertEquals(INVALID_STATUS, call.invokeExact(VALID_BUFFER, 0, shared, SHARED_BYTES, overlap, 4) as Int)
            assertContentEquals(prior, shared.toArray(JAVA_BYTE))
        }
    }

    private companion object {

        const val TIMEOUT_SECONDS = 5L
        const val SENTINEL: Byte = 42
        const val SHARED_BYTES = 8
    }
}
