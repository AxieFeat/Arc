package arc.gl.graphics

/** Nonblocking FIFO of pairs. A completed result stays owned until the caller polls it. */
internal class TimestampSlots(private val capacity: Int, counterBits: Int) {

    private val mask: Long
    private var first = 0
    private var count = 0
    private var recording = -1

    val hasPending: Boolean get() = count != 0

    init {
        require(capacity in 1..Int.MAX_VALUE / 2) { "Invalid timestamp capacity: $capacity" }
        require(counterBits in 1..Long.SIZE_BITS) { "Invalid timestamp bit width: $counterBits" }
        mask = -1L ushr (Long.SIZE_BITS - counterBits)
    }

    inline fun begin(stamp: (Int) -> Unit): Boolean {
        check(recording == -1) { "A timestamp region is already recording" }
        if (count == capacity) return false
        val slot = (first + count) % capacity
        stamp(slot * 2)
        recording = slot
        return true
    }

    inline fun end(stamp: (Int) -> Unit) {
        check(recording >= 0) { "No timestamp region is recording" }
        stamp(recording * 2 + 1)
        recording = -1
        count++
    }

    inline fun poll(available: (Int) -> Boolean, value: (Int) -> Long): Long? {
        if (!hasPending) return null
        val start = first * 2
        val end = start + 1
        // Never request a result that could block, even if a driver reports the pair out of order.
        if (!available(end) || !available(start)) return null
        val duration = (value(end) - value(start)) and mask
        first = (first + 1) % capacity
        count--
        return if (duration < 0L) Long.MAX_VALUE else duration
    }
}
