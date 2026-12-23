package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

private const val RELEASE_ERROR = "release"

class TargetStorageTest {

    @Test
    fun keepsOldOnAllocationFailure() {
        val target = Storage()
        assertTrue(target.resizeStorage(4, 4, 8))
        val old = target.framebuffer()
        target.failAllocate = true
        target.failRelease = true

        val failure = assertFailsWith<IllegalStateException> { target.resizeStorage(8, 8, 8) }
        assertEquals("allocate", failure.message)
        assertEquals(RELEASE_ERROR, failure.suppressedExceptions.single().message)
        assertEquals(old, target.framebuffer())
        assertEquals(listOf(2), target.released)

        target.failRelease = false
        target.destroyStorage()
        target.destroyStorage()
        assertEquals(listOf(2, 1), target.released)
    }

    @Test
    fun destroyChecksBoundAndClosed() {
        val target = Storage()
        assertTrue(target.resizeStorage(4, 4, 8))
        assertFalse(target.resizeStorage(4, 4, 8))
        target.bound = target.framebuffer()

        assertFailsWith<IllegalStateException> { target.destroyStorage() }
        assertEquals(emptyList(), target.released)

        target.bound = 0
        target.failRelease = true
        assertFailsWith<IllegalStateException> { target.destroyStorage() }
        target.destroyStorage()

        assertEquals(listOf(1), target.released)
        assertFailsWith<IllegalStateException> { target.framebuffer() }
        assertFailsWith<IllegalStateException> { target.resizeStorage(4, 4, 8) }
    }

    @Test
    fun rejectsBoundResolveTarget() {
        val target = Storage()
        target.resizeStorage(4, 4, 8)
        target.bound = -target.framebuffer()
        assertFailsWith<IllegalStateException> { target.resizeStorage(8, 8, 8) }
        assertFailsWith<IllegalStateException> { target.destroyStorage() }
        target.bound = 0
        target.destroyStorage()
        assertEquals(listOf(1), target.released)
    }

    @Test
    fun resolvesValidReadsOnce() {
        val target = Storage()
        target.resizeStorage(4, 4, 8)
        target.framebuffer()

        assertFailsWith<IllegalArgumentException> { target.attachment(-1) }
        assertFailsWith<IllegalArgumentException> { target.attachment(1) }
        assertEquals(0, target.resolves)

        assertEquals(1, target.attachment(0))
        assertEquals(1, target.attachment(0))
        assertEquals(1, target.resolves)
        target.destroyStorage()
    }

    @Test
    fun discardsNewOnReleaseFailure() {
        val target = Storage()
        target.resizeStorage(4, 4, 8)
        target.failRelease = true
        val error = assertFailsWith<IllegalStateException> { target.resizeStorage(8, 8, 8) }
        assertEquals(RELEASE_ERROR, error.message)
        assertEquals(1, error.suppressedExceptions.size)
        assertEquals(listOf(1, 2), target.released)
        target.destroyStorage()
        assertFailsWith<IllegalStateException> { target.framebuffer() }
    }

    @Test
    fun changesOnlyDifferentSelectors() {
        val target = Storage()
        val calls = mutableListOf<Int>()
        target.read(1, calls::add) { calls.add(-1) }
        assertEquals(listOf(-1), calls)

        calls.clear()
        target.read(0, calls::add) { calls.add(-1) }
        assertEquals(listOf(1, -1, 0), calls)
    }

    @Test
    fun restoresSelectorAfterFailures() {
        val target = Storage()
        val draw = IllegalStateException("blit")
        val reset = IllegalStateException("restore")
        val calls = mutableListOf<Int>()
        val failure = assertFailsWith<IllegalStateException> {
            target.read(0, { value ->
                calls.add(value)
                if (value == 0) throw reset
            }) { throw draw }
        }
        assertSame(draw, failure)
        assertSame(reset, failure.suppressedExceptions.single())
        assertEquals(listOf(1, 0), calls)

        val shared = IllegalStateException("both")
        assertSame(shared, assertFailsWith<IllegalStateException> { target.read(0, { throw shared }) { error("unexpected blit") } })
        assertTrue(shared.suppressedExceptions.isEmpty())
    }

    private class Storage : TargetStorage(Attachment(4, 4, depthStencil = false, samples = 2)) {

        var failAllocate = false
        var failRelease = false
        var bound = 0
        var resolves = 0
        val released = mutableListOf<Int>()
        private var nextId = 0

        fun read(previous: Int, select: (Int) -> Unit, blit: () -> Unit) {
            storage.withReadSelection(previous, 1, select, blit)
        }

        override fun allocate(next: Allocation) {
            next.draw = ++nextId
            next.resolved = -next.draw
            next.colors[0] = next.draw
            check(!failAllocate) { "allocate" }
        }

        override fun release(old: Allocation) {
            released.add(old.draw)
            check(!failRelease) { RELEASE_ERROR }
        }

        override fun active(framebuffer: Int): Boolean = bound == framebuffer

        override fun resolve(source: Allocation) {
            resolves++
        }
    }
}
