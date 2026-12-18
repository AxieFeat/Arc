package arc.graphics

/**
 * Shared attachment lifetime for immediate drivers. Keep the previous allocation on failure.
 */
abstract class TargetStorage(val config: Attachment) {

    protected class Allocation(val width: Int, val height: Int, val colors: IntArray) {

        var resolved = 0
        var draw = 0
        var depth = 0
        var colorBuffer = 0
        var depthBuffer = 0
    }

    protected var storage = Allocation(0, 0, IntArray(config.colors))
        private set
    private var dirty = false

    protected abstract fun allocate(next: Allocation)
    protected abstract fun release(old: Allocation)
    protected abstract fun active(framebuffer: Int): Boolean
    protected abstract fun resolve(source: Allocation)

    fun resizeStorage(width: Int, height: Int, maximum: Int): Boolean {
        require(width in 1..maximum && height in 1..maximum)
        if (width == storage.width && height == storage.height) return false
        check(storage.draw == 0 || !active(storage.draw)) { "Unbind a render target before resizing it" }

        val next = Allocation(width, height, IntArray(config.colors))
        try {
            allocate(next)
        } catch (failure: Throwable) {
            release(next)
            throw failure
        }
        release(storage)
        storage = next
        dirty = false
        return true
    }

    fun framebuffer(): Int {
        dirty = config.samples > 1
        return storage.draw
    }

    fun attachment(index: Int): Int {
        check(!active(storage.draw)) { "Cannot read an active attachment" }
        if (dirty) {
            resolve(storage)
            dirty = false
        }
        return if (index < 0) storage.depth else storage.colors[index]
    }

    fun destroyStorage() = release(storage)
}
