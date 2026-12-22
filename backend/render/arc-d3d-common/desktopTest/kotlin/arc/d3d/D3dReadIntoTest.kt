package arc.d3d

import arc.graphics.BufferDescription
import arc.graphics.BufferUsage
import arc.graphics.MemoryUsage
import arc.window.Win32Window
import arc.window.WindowMetrics
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

internal class D3dReadIntoTest {

    private var calls = 0
    private var latest: ByteArray? = null
    private val window = d3dTestProxy<Win32Window> { method, _ ->
        when (method) {
            "getMetrics" -> WindowMetrics(16, 16, 16, 16)
            "isVsync" -> false
            else -> error(method)
        }
    }
    private val native = d3dTestProxy<D3dBridge> { method, _ ->
        when (method) {
            "downlevel", "ready" -> false
            "begin", "present", "buffer", "copy", "release" -> null
            else -> error("Unexpected native call: $method")
        }
    }
    private val bridge = object : D3dBridge by native {
        override fun readInto(id: Int, offset: Int, destination: ByteArray, destinationOffset: Int, size: Int) {
            calls++
            latest = destination
            repeat(size) { destination[destinationOffset + it] = (offset + it).toByte() }
        }
    }
    private val context = D3dContext(window, "d3d11", bridge, 1) {}

    @Test
    fun readsIntoExactCallerInterval() {
        val source = D3dBuffer(context, BufferDescription(16, setOf(BufferUsage.TRANSFER_SOURCE)))
        val target = D3dBuffer(context, BufferDescription(16, setOf(BufferUsage.TRANSFER_DESTINATION), MemoryUsage.READBACK))
        source.publish(0, 16)
        context.beginFrame()
        source.copyTo(target, 8, 0, 4)
        val output = ByteArray(8) { -1 }
        assertFalse(target.isReady)
        assertFailsWith<IllegalStateException> { target.readInto(output, 4, 2, 4) }
        context.endFrame()

        assertFailsWith<IllegalArgumentException> { target.readInto(output, 4, output.lastIndex, 4) }
        assertFailsWith<IllegalArgumentException> { target.readInto(output, 0, 2, 4) }
        assertContentEquals(ByteArray(8) { -1 }, output)
        target.readInto(output, 16, 8, 0)
        assertEquals(0, calls)
        target.readInto(output, 4, 2, 4)
        assertSame(output, latest)
        assertEquals(1, calls)
        val expected = ByteArray(8) { index -> if (index in 2 until 6) (index + 2).toByte() else -1 }
        assertContentEquals(expected, output)
        assertTrue(target.isReady)
        target.cleanup()
        source.cleanup()
    }
}
