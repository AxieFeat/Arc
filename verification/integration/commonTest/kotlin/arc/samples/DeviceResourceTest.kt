package arc.samples

import arc.graphics.DeviceResource
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class DeviceResourceTest {

    @Test
    fun keepsOnlyCompatibleResources() {
        val context = TestRenderContext()
        var closed = 0
        val resource = DeviceResource { _, scope -> scope.own(AutoCloseable { closed++ }) }
        val first = resource.get(context)
        context.surfaceGeneration++
        assertSame(first, resource.get(context))
        assertEquals(0, closed)

        context.resourceGeneration++
        val next = resource.get(context)
        assertNotSame(first, next)
        assertEquals(1, closed)

        // Different contexts can have the same numeric generation.
        assertNotSame(next, resource.get(TestRenderContext(context.resourceGeneration)))
        assertEquals(2, closed)
        resource.close()
        resource.close()
        assertEquals(3, closed)
        assertFailsWith<IllegalStateException> { resource.get(context) }
    }

    @Test
    fun rollsBackFailedBuild() {
        val context = TestRenderContext()
        val released = mutableListOf<Int>()
        var attempt = 0
        val resource = DeviceResource { _, scope ->
            scope.own(AutoCloseable { released += 1 })
            scope.own(AutoCloseable { released += 2 })
            attempt++
            if (attempt == 1) error("Upload failed")
            attempt
        }

        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(listOf(2, 1), released)
        assertEquals(2, resource.get(context))
        resource.close()
        assertEquals(listOf(2, 1, 2, 1), released)
    }

    @Test
    fun retriesAfterRecursiveBuild() {
        val context = TestRenderContext()
        var closed = 0
        var recursive = true
        var pending: DeviceResource<Unit>? = null
        val resource = DeviceResource<Unit> { current, scope ->
            scope.own(AutoCloseable { closed++ })
            if (recursive) {
                recursive = false
                checkNotNull(pending).get(current)
            }
        }
        pending = resource

        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(1, closed)
        resource.get(context)
        resource.close()
        assertEquals(2, closed)
    }

    @Test
    fun rejectsCloseDuringBuild() {
        val context = TestRenderContext()
        var closed = 0
        var pending: DeviceResource<Unit>? = null
        val resource = DeviceResource<Unit> { _, scope ->
            scope.own(AutoCloseable { closed++ })
            checkNotNull(pending).close()
        }
        pending = resource
        assertFailsWith<IllegalStateException> { resource.get(context) }
        assertEquals(1, closed)
    }
}
