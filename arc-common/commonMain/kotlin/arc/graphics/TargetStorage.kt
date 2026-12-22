package arc.graphics

/**
 * Shared attachment lifetime for immediate drivers. Keep the previous allocation if a new allocation fails.
 */
abstract class TargetStorage(val config: Attachment) {

    protected class Allocation(val width: Int, val height: Int, val colors: IntArray) {

        var resolved = 0
        var draw = 0
        var depth = 0
        var colorBuffer = 0
        var depthBuffer = 0

        /** A shared draw framebuffer may have color reads disabled by its host. Never persist a different selector on it. */
        inline fun withReadSelection(previous: Int, color: Int, select: (Int) -> Unit, blit: () -> Unit) {
            if (previous == color) {
                blit()
                return
            }
            try {
                select(color)
                blit()
            } catch (failure: Throwable) {
                try {
                    select(previous)
                } catch (cleanup: Throwable) {
                    if (cleanup !== failure) failure.addSuppressed(cleanup)
                }
                throw failure
            }
            select(previous)
        }
    }

    protected var storage = Allocation(0, 0, IntArray(config.colors))
        private set
    private var dirty = false
    private var closed = false

    private val isStorageActive: Boolean
        get() = storage.draw != 0 && (active(storage.draw) || storage.resolved != storage.draw && active(storage.resolved))

    protected abstract fun allocate(next: Allocation)
    protected abstract fun release(old: Allocation)
    protected abstract fun active(framebuffer: Int): Boolean
    protected abstract fun resolve(source: Allocation)

    fun resizeStorage(width: Int, height: Int, maximum: Int): Boolean {
        check(!closed) { "Render target storage is closed" }
        require(width in 1..maximum && height in 1..maximum)
        if (width == storage.width && height == storage.height) return false
        check(!isStorageActive) { "Unbind a render target before resizing it" }

        val next = Allocation(width, height, IntArray(config.colors))
        try {
            allocate(next)
        } catch (failure: Throwable) {
            releaseAfterFailure(next, failure)
            throw failure
        }
        try {
            if (storage.width != 0) release(storage)
        } catch (failure: Throwable) {
            // Old handles may be partially destroyed; neither allocation can be used safely.
            closed = true
            releaseAfterFailure(next, failure)
            throw failure
        }
        storage = next
        dirty = false
        return true
    }

    fun framebuffer(): Int {
        checkAllocated()
        dirty = config.samples > 1
        return storage.draw
    }

    fun attachment(index: Int): Int {
        checkAllocated()
        require(index in storage.colors.indices || index == -1 && config.depthStencil) { "Invalid attachment $index" }
        check(!active(storage.draw)) { "Cannot read an active attachment" }
        if (dirty) {
            resolve(storage)
            dirty = false
        }
        return if (index < 0) storage.depth else storage.colors[index]
    }

    /** Release the current allocation once. The storage cannot be reused after destruction. */
    fun destroyStorage() {
        if (closed) return
        check(!isStorageActive) { "Unbind a render target before destroying it" }
        closed = true
        if (storage.width != 0) release(storage)
    }

    private fun checkAllocated() {
        check(!closed && storage.width != 0) { "Render target storage is not allocated" }
    }

    private fun releaseAfterFailure(allocation: Allocation, failure: Throwable) {
        try {
            release(allocation)
        } catch (cleanup: Throwable) {
            if (cleanup !== failure) failure.addSuppressed(cleanup)
        }
    }
}
