package arc.graphics

/** Owns the newest readback fence until it signals, is superseded, or the buffer closes. */
internal class ReadbackFence {

    private var handle = 0L
    private var untracked = false

    inline fun record(create: () -> Long, release: (Long) -> Unit) {
        // The copy is already queued. Its predecessor cannot establish completion if creation fails.
        untracked = true
        val next = create()
        check(next != 0L) { "Could not fence the buffer copy" }
        val previous = handle
        handle = next
        untracked = false
        if (previous != 0L) release(previous)
    }

    inline fun ready(block: Boolean, await: (Long, Boolean) -> Boolean, release: (Long) -> Unit): Boolean {
        check(!untracked) { "Could not track the most recent buffer copy" }
        val pending = handle
        if (pending == 0L) return true
        if (!await(pending, block)) return false
        clear(release)
        return true
    }

    inline fun clear(release: (Long) -> Unit) {
        val pending = handle
        handle = 0L
        untracked = false
        if (pending != 0L) release(pending)
    }
}
