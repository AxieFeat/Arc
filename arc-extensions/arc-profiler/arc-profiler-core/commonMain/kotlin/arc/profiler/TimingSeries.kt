package arc.profiler

/** Preallocated nanosecond samples. Sorting happens only when the measurement is complete. */
class TimingSeries(capacity: Int) {

    private val samples = LongArray(capacity)

    /** Number of recorded intervals. */
    var size = 0
        private set

    /** Record one interval without resizing. */
    fun add(nanos: Long) {
        require(nanos >= 0 && size < samples.size)
        samples[size++] = nanos
    }

    /** Nearest-rank percentile in nanoseconds. */
    @Suppress("MagicNumber")
    fun percentile(percent: Int): Long {
        require(size > 0 && percent in 1..100)
        samples.sort(0, size)
        return samples[((size.toLong() * percent - 1) / 100).toInt()]
    }
}
