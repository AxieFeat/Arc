package arc

import arc.window.SurfaceHost
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job

internal class SessionLoads(private val host: SurfaceHost) : AutoCloseable {

    private val loads = mutableSetOf<Job>()
    private var closed = false

    suspend fun <T> submit(load: suspend () -> T, upload: (T) -> Unit) {
        val generation = host.deviceGeneration
        val data = coroutineScope {
            val job = coroutineContext.job
            loads.add(job)
            try {
                load()
            } finally {
                loads.remove(job)
            }
        }

        currentCoroutineContext().ensureActive()
        if (closed || generation != host.deviceGeneration) {
            throw CancellationException("The destination device is no longer available")
        }
        upload(data)
    }

    override fun close() {
        closed = true

        // Cancelling a suspended load can remove it from the set immediately.
        if (loads.isNotEmpty()) loads.toList().forEach { it.cancel() }
    }
}
