package arc.d3d

import java.nio.ByteBuffer
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

internal class D3dUploadsTest {

    private var transfers = 0
    private var fail = false
    private var latest: ByteBuffer? = null
    private val bridge = object : D3dBridge by d3dTestProxy({ method, _ -> error(method) }) {
        override fun write(id: Int, offset: Int, data: ByteBuffer) {
            assertEquals(2, id)
            assertEquals(8, offset)
            assertTrue(data.isDirect)
            assertEquals(0, data.position())
            assertEquals(data.capacity(), data.limit())
            if (fail) error("Write failed")
            latest = data
            transfers++
        }
    }
    private val uploads = D3dUploads(bridge)

    private fun write(source: ByteBuffer, bytes: Int): ByteBuffer {
        uploads.write(2, 8, source, bytes)
        return checkNotNull(latest)
    }

    @Test
    fun respectsHeapAndDirectSlices() {
        val source = ByteBuffer.wrap(byteArrayOf(-1, -1, 1, 2, 3, 4, 0, 0, -1)).asReadOnlyBuffer()
        source.position(2).limit(8)
        val heap = write(source, 3)
        assertEquals(3, heap.capacity())
        assertContentEquals(byteArrayOf(1, 2, 3), ByteArray(3).also { heap.get(0, it) })
        assertEquals(2, source.position())
        assertEquals(8, source.limit())

        val direct = ByteBuffer.allocateDirect(16)
        direct.position(3).limit(8)
        val slice = write(direct.asReadOnlyBuffer(), 2)
        direct.put(3, 4)
        assertEquals(2, slice.capacity())
        assertEquals(4, slice[0].toInt())
        assertEquals(3, direct.position())
        assertEquals(8, direct.limit())
    }

    @Test
    fun capsScratchAndDropsItOnClear() {
        val small = ByteBuffer.allocate(16)
        val first = write(small, 16)
        val large = ByteBuffer.allocate((1 shl 20) + 1)
        val dedicated = write(large, large.capacity())
        small.put(0, 3)
        assertEquals(3, write(small, 2)[0].toInt())
        assertEquals(3, first[0].toInt())
        assertEquals(0, dedicated[0].toInt())

        uploads.clear()
        small.put(0, 8)
        assertEquals(8, write(small, 1)[0].toInt())
        assertEquals(3, first[0].toInt())
    }

    @Test
    fun failedWritesCanBeRetried() {
        val small = ByteBuffer.wrap(byteArrayOf(1, 2))
        fail = true
        assertFailsWith<IllegalStateException> { write(small, 2) }
        fail = false
        assertFailsWith<IllegalArgumentException> { write(small, 0) }
        assertFailsWith<IllegalArgumentException> { write(small, 3) }
        assertEquals(0, transfers)
        small.position(1)
        assertEquals(2, write(small, 1)[0].toInt())
        assertEquals(1, transfers)
        assertEquals(1, small.position())
    }
}
