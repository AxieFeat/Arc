package arc.raytracing

internal const val DEFAULT_BYTES = 64L * 1024 * 1024

/**
 * History belongs to one camera. Only submitted frames advance the sequence.
 */
class RayHistory {

    data class Key(val generation: Long, val width: Int, val height: Int, val revision: Long, val scale: Float = 1f)

    private var previous: Key? = null
    var samples = 0
        private set
    var frames = 0
        private set

    fun begin(key: Key, cut: Boolean = false): Int {
        require(key.width > 0 && key.height > 0 && key.scale > 0f && key.scale.isFinite())
        if (previous != key || cut) {
            samples = 0
            frames = 0
            previous = key
        }
        return samples
    }

    fun commit(samplesPerPixel: Int) {
        check(previous != null)
        require(samplesPerPixel in 1..Int.MAX_VALUE - samples)
        samples += samplesPerPixel
        frames++
    }
}
