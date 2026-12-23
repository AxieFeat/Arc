package arc

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertSame

class DriverLifetimeTest {

    @Test
    fun repeatedFailureReleasesAll() {
        val lifetime = DriverLifetime()
        val released = mutableListOf<String>()
        val repeated = IllegalStateException("Driver lost")
        val unrelated = IllegalArgumentException("Invalid handle")
        lifetime.defer { released.add("oldest") }
        lifetime.defer {
            released.add("different")
            throw unrelated
        }
        lifetime.defer {
            released.add("repeated")
            throw repeated
        }
        lifetime.defer {
            released.add("newest")
            throw repeated
        }

        val failure = assertFailsWith<IllegalStateException> { lifetime.close() }
        assertSame(repeated, failure)
        assertEquals(listOf(unrelated), failure.suppressedExceptions)
        assertEquals(listOf("newest", "repeated", "different", "oldest"), released)
        lifetime.close()
        assertEquals(4, released.size)
    }

    @Test
    fun rollbackPreservesFailure() {
        val lifetime = DriverLifetime()
        val primary = IllegalStateException("Cannot allocate")
        var released = 0
        lifetime.defer { released++ }
        lifetime.defer {
            released++
            throw primary
        }
        val failure = assertFailsWith<IllegalStateException> {
            lifetime.acquire<AutoCloseable> { throw primary }
        }
        assertSame(primary, failure)
        assertEquals(2, released)
        assertEquals(emptyList(), failure.suppressedExceptions)
        lifetime.close()
        assertEquals(2, released)
    }
}
