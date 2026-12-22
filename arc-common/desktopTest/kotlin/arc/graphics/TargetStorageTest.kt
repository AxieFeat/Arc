package arc.graphics

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TargetStorageTest {

    @Test
    fun keepsOldAllocationAndOriginalExceptionWhenNewAllocationFails() {
        val target = Storage()
        assertTrue(target.resizeStorage(4, 4, 8))
        val old = target.framebuffer()
        target.failAllocate = true
        target.failRelease = true

        val failure = assertFailsWith<IllegalStateException> { target.resizeStorage(8, 8, 8) }
        assertEquals("allocate", failure.message)
        assertEquals("release", failure.suppressedExceptions.single().message)
        assertEquals(old, target.framebuffer())
        assertEquals(listOf(2), target.released)

        target.failRelease = false
        target.destroyStorage()
        target.destroyStorage()
        assertEquals(listOf(2, 1), target.released)
    }

    @Test
    fun refusesToDestroyBoundStorageAndDoesNotReleaseTwiceOnFailure() {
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
    fun cannotReplaceOrDestroyWhileResolvedFramebufferIsBound() {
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
    fun rejectsInvalidAttachmentWithoutResolvingAndResolvesOnceAfterDrawing() {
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
    fun discardsNewAllocationIfOldAllocationCannotBeReleased() {
        val target = Storage()
        target.resizeStorage(4, 4, 8)
        target.failRelease = true
        val error = assertFailsWith<IllegalStateException> { target.resizeStorage(8, 8, 8) }
        assertEquals("release", error.message)
        assertEquals(1, error.suppressedExceptions.size)
        assertEquals(listOf(1, 2), target.released)
        target.destroyStorage()
        assertFailsWith<IllegalStateException> { target.framebuffer() }
    }

    private class Storage : TargetStorage(Attachment(4, 4, depthStencil = false, samples = 2)) {

        var failAllocate = false
        var failRelease = false
        var bound = 0
        var resolves = 0
        val released = mutableListOf<Int>()
        private var nextId = 0

        override fun allocate(next: Allocation) {
            next.draw = ++nextId
            next.resolved = -next.draw
            next.colors[0] = next.draw
            check(!failAllocate) { "allocate" }
        }

        override fun release(old: Allocation) {
            released.add(old.draw)
            check(!failRelease) { "release" }
        }

        override fun active(framebuffer: Int): Boolean = bound == framebuffer

        override fun resolve(source: Allocation) {
            resolves++
        }
    }
}
