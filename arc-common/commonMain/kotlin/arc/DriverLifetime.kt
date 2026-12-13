package arc

/**
 * Owns one initialization attempt. Register each successful step immediately.
 * Both shutdown and rollback release all steps in reverse order.
 */
class DriverLifetime : AutoCloseable {

    private val releases = mutableListOf<() -> Unit>()
    private var closed = false

    fun defer(release: () -> Unit) {
        check(!closed) { "Driver lifetime is closed" }
        releases.add(release)
    }

    override fun close() {
        if (closed) return
        closed = true

        var failure: Throwable? = null
        for (index in releases.indices.reversed()) {
            try {
                releases[index]()
            } catch (error: Throwable) {
                if (failure == null) failure = error else failure.addSuppressed(error)
            }
        }
        releases.clear()
        if (failure != null) throw failure
    }
}
