package arc.graphics

import arc.util.pattern.Cleanable

/** A bounded FIFO of timestamp pairs. Querying results never waits for a submission. */
interface GpuTimer : ContextResource, Cleanable {

    /** Start a region in the current drawable frame. Returns false if all slots are pending. */
    fun begin(): Boolean

    /** End the current region in the same frame. */
    fun end()

    /** Return the oldest completed interval in nanoseconds, or null until its frame retires. */
    fun poll(): Long?
}
