package arc

/**
 * Owns one initialization attempt. Register each successful step immediately.
 * Both shutdown and rollback release all steps in reverse order.
 */
class DriverLifetime : AutoCloseable {

    private val releases = mutableListOf<() -> Unit>()
    private var closed = false

    /**
     * Close already acquired resources if the next allocation fails.
     *
     * @param T Resource type managed by this lifetime.
     * @param create Factory invoked before registering ownership.
     *
     * @return Newly created value owned by this lifetime.
     */
    fun <T : AutoCloseable> acquire(create: () -> T): T {
        check(!closed) { "Driver lifetime is closed" }
        try {
            val value = create()
            defer { value.close() }
            return value
        } catch (failure: Throwable) {
            runCatching { close() }.exceptionOrNull()?.let { failure.addSuppressed(it) }
            throw failure
        }
    }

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
