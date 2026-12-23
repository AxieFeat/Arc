package arc.profiler

/**
 * Preallocated nanosecond samples. Sorting happens only when the measurement is complete.
 */
class TimingSeries(capacity: Int) {

    private val samples = LongArray(capacity)
    private var sorted = false

    /**
     * Number of recorded intervals.
     */
    var size = 0
        private set

    /**
     * Record one interval without resizing.
     *
     * @param nanos Duration of one sample in nanoseconds.
     */
    fun add(nanos: Long) {
        require(nanos >= 0 && size < samples.size)
        samples[size++] = nanos
        sorted = false
    }

    /**
     * Nearest-rank percentile in nanoseconds.
     *
     * @param percent Percentile rank in the inclusive range 1 to 100.
     *
     * @return Recorded interval at the requested rank in nanoseconds.
     */
    fun percentile(percent: Int): Long {
        require(size > 0 && percent in 1..FULL_PERCENT)

        if (!sorted) {
            samples.sort(0, size)
            sorted = true
        }

        return samples[((size.toLong() * percent - 1) / FULL_PERCENT).toInt()]
    }

    private companion object {

        const val FULL_PERCENT = 100
    }
}
