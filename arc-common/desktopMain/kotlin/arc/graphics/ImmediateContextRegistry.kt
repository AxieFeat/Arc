package arc.graphics

import arc.annotations.InternalApi
import java.lang.ref.WeakReference
import java.util.WeakHashMap

/**
 * Associates LWJGL's live capabilities objects with context-local state. The old generation
 * registry doubles as the state registry: there is no history indexed by monotonically growing IDs.
 * A hot lookup is thread-local and lock-free. Neither the map keys nor fast-path key references
 * keep a discarded capabilities object alive; a host explicitly releases tracked resources
 * before destroying a context while it is still current. Keys must use referential equality,
 * as LWJGL capabilities objects do.
 */
@InternalApi
class ImmediateContextRegistry<K : Any>(
    initialGeneration: Long,
    private val currentKey: () -> K?,
) {

    private var generation = initialGeneration
    private val entries = WeakHashMap<K, Entry<K>>()
    private val cached = ThreadLocal<WeakReference<Entry<K>>>()

    /** Returns the current context on its owning render thread, or null without installed capabilities. */
    fun current(): ImmediateContextState? {
        val key = currentKey()
        if (key == null) {
            cached.remove()
            return null
        }
        val fast = cached.get()?.get()
        if (fast != null && fast.get() === key) return fast.state
        val entry = synchronized(entries) {
            entries.getOrPut(key) { Entry(key, ImmediateContextState(nextGeneration())) }
        }
        entry.state.requireOwner()
        cached.set(entry.cache)
        return entry.state
    }

    /** Retires the active identity after cleanup. Repeated release does not create another context. */
    fun release(expected: ImmediateContextState? = null, cleanup: (ImmediateContextState) -> Unit) {
        val key = currentKey() ?: return
        val entry = synchronized(entries) { entries[key] } ?: return
        val state = entry.state
        if (expected != null && state !== expected) return
        state.requireOwner()
        if (state.releasing) return
        check(state.passes.isEmpty()) { "Close the context's render passes before releasing it" }
        state.releasing = true
        try {
            cleanup(state)
        } finally {
            state.forget()
            synchronized(entries) { entries.remove(key) }
            cached.remove()
        }
    }

    /** For an owned native context being destroyed while another is current; issue no native cleanup in the other context. */
    fun abandon(key: K, expected: ImmediateContextState) {
        expected.requireOwner()
        synchronized(entries) {
            if (entries[key]?.state !== expected) return
            entries.remove(key)
        }
        expected.forget()
        if (cached.get()?.get()?.state === expected) cached.remove()
    }

    private fun nextGeneration(): Long {
        val next = Math.incrementExact(generation)
        check(next != 0L) { "Graphics context generations are exhausted" }
        generation = next
        return next
    }

    private class Entry<K : Any>(key: K, val state: ImmediateContextState) : WeakReference<K>(key) {

        val cache = WeakReference(this)
    }
}
