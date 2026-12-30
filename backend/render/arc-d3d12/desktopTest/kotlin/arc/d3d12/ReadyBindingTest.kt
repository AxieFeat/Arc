package arc.d3d12

import arc.d3d.D3dDriver
import arc.d3d.DxrBridge
import java.lang.foreign.Arena
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.SymbolLookup
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.util.Optional
import java.util.concurrent.atomic.AtomicReference
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue

class ReadyBindingTest {

    @Test
    fun selectsReadyRoute() {
        assertSame(Native, selectD3d12Bridge(panamaReady = false, panamaUpload = false))
        assertSame(ReadyBridge, selectD3d12Bridge(panamaReady = true, panamaUpload = false))
        assertIs<UploadBridge>(selectD3d12Bridge(panamaReady = false, panamaUpload = true))
        assertIs<UploadBridge>(selectD3d12Bridge(panamaReady = true, panamaUpload = true))

        val selectors = Class.forName("arc.d3d12.Direct3D12Kt")
        val explicit = selectors.getDeclaredMethod("selectD3d12Bridge", java.lang.Boolean.TYPE, java.lang.Boolean.TYPE)
        assertSame(DxrBridge::class.java, explicit.returnType)
        assertFailsWith<NoSuchMethodException> {
            selectors.getDeclaredMethod("selectD3d12Bridge", java.lang.Boolean.TYPE)
        }
        val failure = AtomicReference<Throwable?>()
        Thread.ofVirtual().start {
            failure.set(runCatching { ReadyBridge.ready(1) }.exceptionOrNull())
        }.join()
        val rejected = assertIs<IllegalStateException>(failure.get())
        assertTrue("platform render thread" in rejected.message.orEmpty())
    }

    @Test
    fun checksReadyStatusAndOutput() {
        Arena.ofConfined().use { arena ->
            val method = MethodHandles.lookup().findStatic(
                ReadyBindingTest::class.java,
                "probe",
                MethodType.methodType(Integer.TYPE, Integer.TYPE, MemorySegment::class.java, MemorySegment::class.java, Integer.TYPE)
            )
            val address = Linker.nativeLinker().upcallStub(method, ReadyBinding.DESCRIPTOR, arena)
            val binding = ReadyBinding(lookup(address))
            assertFalse(binding.ready(0))
            assertTrue(binding.ready(Int.MIN_VALUE))
            assertFailsWith<IllegalStateException> { binding.ready(UNWRITTEN) }
            assertFailsWith<IllegalStateException> { binding.ready(INVALID_BOOLEAN) }
            val failure = assertFailsWith<IllegalStateException> { binding.ready(FAILED) }
            assertEquals(MESSAGE, failure.message)
            assertFalse(binding.ready(0))
        }
    }

    @Test
    fun rejectsInvalidReadyExports() {
        val missing = assertFailsWith<IllegalStateException> { ReadyBinding(lookup(null)) }
        assertTrue(READY_SYMBOL in missing.message.orEmpty())
        assertFailsWith<IllegalStateException> { ReadyBinding(lookup(MemorySegment.NULL)) }
        assertFailsWith<IllegalStateException> { ReadyBinding(lookup(MemorySegment.ofArray(byteArrayOf(0)))) }
    }

    @Test
    fun actualReadyNoOwner() {
        assumeTrue(System.getProperty("os.name").startsWith("Windows") && System.getProperty("os.arch") in setOf("amd64", "x86_64"))
        D3dDriver("d3d12", ReadyBridge).loadLibrary()
        val address = SymbolLookup.loaderLookup().find(READY_SYMBOL).orElseThrow()
        val query = Linker.nativeLinker().downcallHandle(address, ReadyBinding.DESCRIPTOR)
        Arena.ofConfined().use { arena ->
            val output = arena.allocate(JAVA_INT)
            val capacity = ReadyBinding.ERROR_CAPACITY
            val diagnostic = arena.allocate(capacity.toLong() + 1)
            output.set(JAVA_INT, 0L, -1)
            assertEquals(1, query.invokeExact(1, output, diagnostic, capacity + 1) as Int)
            assertEquals(-1, output.get(JAVA_INT, 0L))
            assertEquals("Invalid D3D12 readiness arguments", diagnostic.getString(0L))
            assertEquals(2, query.invokeExact(1, output, diagnostic, capacity) as Int)
            assertEquals(-1, output.get(JAVA_INT, 0L))
            assertEquals("No active Direct3D device on this thread", diagnostic.getString(0L))
        }
    }

    private fun lookup(address: MemorySegment?): SymbolLookup = SymbolLookup { name ->
        if (name == READY_SYMBOL) Optional.ofNullable(address) else Optional.empty()
    }

    companion object {

        private const val READY_SYMBOL = "arc_d3d12_ready_v1"
        private const val UNWRITTEN = 1
        private const val INVALID_BOOLEAN = 2
        private const val FAILED = 3
        private const val MESSAGE = "Readiness failed"

        @JvmStatic
        fun probe(id: Int, output: MemorySegment, error: MemorySegment, capacity: Int): Int {
            if (capacity != ReadyBinding.ERROR_CAPACITY || output.address() == 0L || error.address() == 0L) return 1
            if (id == UNWRITTEN) return 0
            val result = output.reinterpret(JAVA_INT.byteSize())
            if (id == FAILED) {
                result.set(JAVA_INT, 0L, 1)
                error.reinterpret(capacity.toLong()).setString(0L, MESSAGE)
                return 2
            }
            result.set(JAVA_INT, 0L, if (id == Int.MIN_VALUE) 1 else id)
            return 0
        }
    }
}
