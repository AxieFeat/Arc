package arc.d3d11

import java.lang.foreign.Arena
import java.lang.foreign.FunctionDescriptor
import java.lang.foreign.Linker
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout.ADDRESS
import java.lang.foreign.ValueLayout.JAVA_BYTE
import java.lang.foreign.ValueLayout.JAVA_INT
import java.lang.invoke.MethodHandles
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PanamaFlagTest {

    @Test
    fun rejectsUnwrittenFlags() {
        Arena.ofConfined().use { arena ->
            val linker = Linker.nativeLinker()
            fun unwritten(descriptor: FunctionDescriptor) = linker.downcallHandle(
                linker.upcallStub(MethodHandles.empty(descriptor.toMethodType()), descriptor, arena),
                descriptor,
            )

            // An empty int-returning target reports success without touching the borrowed pointer.
            val downlevel = unwritten(FunctionDescriptor.of(JAVA_INT, ADDRESS))
            val ready = unwritten(FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS))
            val featureFailure = assertFailsWith<IllegalStateException> {
                PanamaBridge.readFlag { output -> downlevel.invokeExact(output) as Int }
            }
            assertEquals(INVALID_FLAG, featureFailure.message)
            val readyFailure = assertFailsWith<IllegalStateException> {
                PanamaBridge.readFlag { output -> ready.invokeExact(1, output) as Int }
            }
            assertEquals(INVALID_FLAG, readyFailure.message)
        }
    }

    @Test
    fun checksFlagWordAndLifetime() {
        var borrowed = MemorySegment.NULL
        fun query(write: (MemorySegment) -> Unit): Boolean = PanamaBridge.readFlag { output ->
            borrowed = output
            write(output)
            0
        }

        assertFalse(query { it.set(JAVA_INT, 0, 0) })
        assertFalse(borrowed.scope().isAlive)
        val partial = assertFailsWith<IllegalStateException> { query { it.set(JAVA_BYTE, 0, 0) } }
        assertEquals(INVALID_FLAG, partial.message)
        assertFalse(borrowed.scope().isAlive)
        val malformed = assertFailsWith<IllegalStateException> { query { it.set(JAVA_INT, 0, 2) } }
        assertEquals(INVALID_FLAG, malformed.message)
        assertTrue(query { it.set(JAVA_INT, 0, 1) })
        assertFalse(borrowed.scope().isAlive)
    }

    @Test
    fun checksStatusBeforeOutput() {
        val failure = assertFailsWith<IllegalStateException> {
            PanamaBridge.readFlag { output ->
                output.set(JAVA_INT, 0, 1)
                2
            }
        }
        assertEquals("Unexpected Direct3D 11 Panama status 2", failure.message)
    }

    private companion object {

        const val INVALID_FLAG = "Invalid or unwritten Direct3D 11 Panama boolean"
    }
}
