package arc.gles.graphics

import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLESCapabilities
import java.util.WeakHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Native reset detection/notification is a host responsibility; replacing capabilities identifies a new context.
 */
internal object GlesContextIdentity {

    private val identities = WeakHashMap<GLESCapabilities, Long>()
    private val next = AtomicLong(Long.MIN_VALUE)
    private val cached = ThreadLocal<Pair<GLESCapabilities, Long>>()

    fun current(): Long {
        val capabilities = try {
            GLES.getCapabilities()
        } catch (_: IllegalStateException) {
            cached.remove()
            return 0
        }
        cached.get()?.let { if (it.first === capabilities) return it.second }
        val generation = synchronized(identities) { identities.getOrPut(capabilities) { next.incrementAndGet() } }
        cached.set(capabilities to generation)
        return generation
    }
}
