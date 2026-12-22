package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame

class ImmediateContextRegistryTest {

    @Test
    fun returnsAndExplicitlyRetires() {
        val first = Any()
        val second = Any()
        var installed: Any? = first
        val registry = ImmediateContextRegistry(0) { installed }
        val left = checkNotNull(registry.current())
        assertEquals(1L, left.generation)
        assertSame(left, registry.current())
        installed = second
        val right = checkNotNull(registry.current())
        assertEquals(2L, right.generation)
        registry.release(left) { error("A stale application must not release the active context") }
        installed = null
        assertNull(registry.current())
        registry.release { error("Nothing to release") }
        installed = first
        assertSame(left, registry.current())
        var releases = 0
        registry.release(left) { state ->
            releases++
            assertSame(left, state)
            assertSame(left, registry.current())
            registry.release { error("Already releasing") }
        }
        registry.release { error("Repeated release must not create another context") }
        assertEquals(1, releases)
        assertEquals(3L, checkNotNull(registry.current()).generation)
        installed = second
        assertSame(right, registry.current())
    }

    @Test
    fun abandonsOnlyDestroyedOwner() {
        val first = Any()
        val second = Any()
        var installed = first
        val registry = ImmediateContextRegistry(0) { installed }
        val abandoned = checkNotNull(registry.current())
        installed = second
        val live = checkNotNull(registry.current())
        registry.abandon(second, abandoned)
        assertSame(live, registry.current())
        registry.abandon(first, abandoned)
        assertSame(live, registry.current())
        installed = first
        assertNotSame(abandoned, registry.current())
        installed = second
        assertSame(live, registry.current())
    }

    @Test
    fun cleanupFailureRetiresIdentity() {
        val key = Any()
        val registry = ImmediateContextRegistry(0) { key }
        val previous = registry.current()
        val failure = IllegalStateException("Driver cleanup")
        assertSame(failure, assertFailsWith<IllegalStateException> { registry.release { throw failure } })
        assertNotSame(previous, registry.current())
    }

    @Test
    fun neverIssuesReservedGeneration() {
        val key = Any()
        assertFailsWith<IllegalStateException> { ImmediateContextRegistry(-1) { key }.current() }
        assertFailsWith<ArithmeticException> { ImmediateContextRegistry(Long.MAX_VALUE) { key }.current() }
    }
}
