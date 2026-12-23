package arc.d3d

import arc.graphics.BufferDescription
import arc.graphics.BufferRange
import arc.graphics.BufferUsage
import arc.graphics.ComputeBinding
import arc.graphics.StorageAccess
import arc.graphics.StorageBuffer
import arc.window.Win32Window
import arc.window.WindowMetrics
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

internal class D3dComputePacketTest {

    private val window = d3dTestProxy<Win32Window> { method, _ ->
        check(method == "getMetrics")
        WindowMetrics(16, 16, 16, 16)
    }
    private val native = d3dTestProxy<D3dBridge> { method, _ ->
        when (method) {
            "downlevel" -> false
            "begin", "buffer", "kernel" -> null
            else -> error("Unexpected native call: $method")
        }
    }
    private var dimensions: IntArray? = null
    private var storage: IntArray? = null
    private var calls = 0
    private val bridge = object : D3dBridge by native {
        override fun dispatch(id: Int, groups: IntArray, bindings: IntArray, constants: IntArray) {
            dimensions = groups
            storage = bindings
            calls++
        }
    }
    private val context = D3dContext(window, "d3d11", bridge, 1) {}
    private val source = "CSMain"
    private val constants = intArrayOf()
    private val access = listOf(ComputeBinding(StorageAccess.WRITE))
    private val buffer = D3dBuffer(context, BufferDescription(16, setOf(BufferUsage.STORAGE)))
    private val resources = listOf(StorageBuffer(BufferRange(buffer, 4, 8)))

    @Test
    fun reusesPacketsPerPipeline() {
        context.beginFrame()
        val first = D3dCompute(context, source, access, 0)
        first.dispatch(resources, 2, 3, 4, constants)
        val initial = dimensions
        val bindings = storage
        assertContentEquals(intArrayOf(2, 3, 4), initial)
        assertContentEquals(intArrayOf(buffer.id, 1, 2), bindings)

        first.dispatch(resources, 1, 8, 16, constants)
        assertSame(initial, dimensions)
        assertSame(bindings, storage)
        assertContentEquals(intArrayOf(1, 8, 16), dimensions)
        val second = D3dCompute(context, source, access, 0)
        second.dispatch(resources, 1, 1, 1, constants)
        assertNotSame(initial, dimensions)
        assertContentEquals(intArrayOf(1, 8, 16), initial)
    }

    @Test
    fun rejectsInvalidGroupCounts() {
        context.beginFrame()
        val pipeline = D3dCompute(context, source, access, 0)
        val limit = 65535
        pipeline.dispatch(resources, 0, 1, limit, constants)
        pipeline.dispatch(resources, 1, 0, 1, constants)
        pipeline.dispatch(resources, limit, 1, 0, constants)
        assertFailsWith<IllegalArgumentException> { pipeline.dispatch(resources, 0, limit + 1, 0, constants) }
        assertFailsWith<IllegalArgumentException> { pipeline.dispatch(resources, -1, 1, 1, constants) }
        assertFailsWith<IllegalArgumentException> { pipeline.dispatch(resources, 1, 1, limit + 1, constants) }
        assertEquals(0, calls)
        assertFailsWith<IllegalArgumentException> { buffer.requireInitialized(4, 8) }
        pipeline.dispatch(resources, limit, limit, limit, constants)
        assertContentEquals(intArrayOf(limit, limit, limit), dimensions)
        buffer.requireInitialized(4, 8)
    }
}
